package com.example.ufc.Service;

import com.example.ufc.Entity.TotalPredictionEntity;
import com.example.ufc.Entity.VoteBoardEntity;
import com.example.ufc.Repository.TotalPredictionRepository;
import com.example.ufc.Repository.VoteBoardRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@AllArgsConstructor
@Service
public class TotalPredictionServiceImpl implements TotalPredictionService {

    private static final String COMBINE_URL = "http://localhost:8000/predict";
    private static final double PRIOR_STRENGTH = 20.0;   // AI 점수의 가치 = 투표 20표
    private static final double MAX_USER_WEIGHT = 0.6;   // 유저 비중 상한

    private final TotalPredictionRepository totalpredictionRepository;
    private final VoteBoardRepository voteBoardRepository;
    private final PredictionService predictionService;
    private final RestTemplate restTemplate;

    // ---------- 내부 유틸 ----------

    private Double fetchAiScore(VoteBoardEntity vote) {
        Map<String, Object> aiResult = predictionService.getPrediction(
                vote.getFighter1Name(), vote.getFighter2Name());
        Object value = aiResult.get("prob_f1");
        return (value instanceof Number) ? ((Number) value).doubleValue() : null;
    }

    /** 상황별 최종 점수 계산 (aiScore는 null 가능) */
    private double calcCombinedScore(Double aiScore, double userRate, double totalVotes) {
        // 1) 투표 없음: 유저 정보가 없으므로 AI만 사용 (AI도 없으면 0.5)
        if (totalVotes <= 0) {
            return aiScore != null ? aiScore : 0.5;
        }

        double w = totalVotes / (totalVotes + PRIOR_STRENGTH);

        // 2) AI 없음: 0.5를 기준으로 유저 투표를 반영 (상한 없음)
        if (aiScore == null) {
            return 0.5 * (1 - w) + userRate * w;
        }

        // 3) 일반: 투표가 적으면 AI 중심, 많아도 유저 비중은 60%까지
        w = Math.min(MAX_USER_WEIGHT, w);
        return aiScore * (1 - w) + userRate * w;
    }

    /** 표시/학습 데이터 필터링용 신뢰도 */
    private String confidenceOf(double totalVotes) {
        if (totalVotes <= 0)  return "NONE";
        if (totalVotes < 10)  return "LOW";
        if (totalVotes < 30)  return "MEDIUM";
        return "HIGH";
    }

    // ---------- 서비스 로직 ----------

    @Override
    @Transactional
    public void saveInitialAiScore(VoteBoardEntity vote) {
        TotalPredictionEntity prediction = new TotalPredictionEntity();
        prediction.setVoteBoard(vote);
        prediction.setAiScore(fetchAiScore(vote));   // 실패하면 null 그대로 저장
        totalpredictionRepository.save(prediction);
    }

    @Override
    @Transactional
    public void finalizePrediction(Long boardNum) {
        VoteBoardEntity vote = voteBoardRepository.findByBoardNum(boardNum)
                .orElseThrow(() -> new RuntimeException(
                        "게시글 데이터를 찾을 수 없습니다. boardNum: " + boardNum));

        if (!vote.isClosed()) {
            throw new IllegalStateException("해당 게시글은 아직 마감 처리가 되지 않았습니다.");
        }

        TotalPredictionEntity prediction = totalpredictionRepository.findByVoteBoard(vote)
                .orElseGet(TotalPredictionEntity::new);
        prediction.setVoteBoard(vote);

        // AI 점수가 비어 있으면 재시도 (그래도 null이면 null로 두고 계산 단계에서 처리)
        if (prediction.getAiScore() == null) {
            prediction.setAiScore(fetchAiScore(vote));
        }
        Double aiScore = prediction.getAiScore();

        double f1Votes = vote.getFighter1Votes();
        double total = f1Votes + vote.getFighter2Votes();
        double userRate = (total > 0) ? f1Votes / total : 0.5;   // 0표면 의미 없는 값
        prediction.setUserVoteRate(userRate);

        double combined;
        try {
            Map<String, Object> req = new HashMap<>();
            req.put("ai_score", aiScore);        // null 가능
            req.put("user_rate", userRate);
            req.put("total_votes", total);

            Map<?, ?> res = restTemplate.postForObject(COMBINE_URL, req, Map.class);
            combined = (res != null && res.get("combined_score") != null)
                    ? Double.parseDouble(res.get("combined_score").toString())
                    : calcCombinedScore(aiScore, userRate, total);
        } catch (Exception e) {
            System.err.println("결합 서버 통신 실패, 백업 수식 사용: " + e.getMessage());
            combined = calcCombinedScore(aiScore, userRate, total);
        }
        prediction.setCombineScore(combined);

        System.out.printf("[예측] board=%d, votes=%.0f, confidence=%s, ai=%s, combined=%.3f%n",
                boardNum, total, confidenceOf(total), aiScore, combined);

        totalpredictionRepository.save(prediction);
    }

    @Override
    @Transactional
    public void updateActualWinner(Long boardNum, Integer winner) {
        VoteBoardEntity vote = voteBoardRepository.findByBoardNum(boardNum)
                .orElseThrow(() -> new RuntimeException("게시글 데이터를 찾을 수 없습니다. boardNum: " + boardNum));
        TotalPredictionEntity prediction = totalpredictionRepository.findByVoteBoard(vote)
                .orElseThrow(() -> new RuntimeException("예측 데이터를 찾을 수 없습니다. boardNum: " + boardNum));

        prediction.setActualWinner(winner);
        totalpredictionRepository.save(prediction);
    }
}