package com.example.ufc.Service;

import com.example.ufc.DTO.FighterDTO;
import com.example.ufc.Entity.FighterEntity;
import com.example.ufc.Repository.FighterRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TrendServiceImp implements TrendService {

    @Autowired
    FighterRepository fighterRepository;

    ObjectMapper objectMapper = new ObjectMapper();

    private Map<String, List<FighterDTO>> fetchAllTrendFighters(String scoreType) {
        long tStart = System.nanoTime();
        List<FighterEntity> allFighters = fighterRepository.findAll();
        List<FighterDTO> payload = allFighters.stream()
                .map(FighterDTO::fromEntity)
                .collect(Collectors.toList());

        List<Map<String, Object>> mapPayload = payload.stream()
                .map(dto -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("name", dto.getName());
                    map.put("height", dto.getHeight());
                    map.put("weight", dto.getWeight());
                    map.put("reach", dto.getReach());
                    map.put("stance", dto.getStance());
                    map.put("slpm", dto.getSlpm());
                    map.put("strAcc", dto.getStrAcc());
                    map.put("sapm", dto.getSapm());
                    map.put("strDef", dto.getStrDef());
                    map.put("tdAvg", dto.getTdAvg());
                    map.put("tdAcc", dto.getTdAcc());
                    map.put("tdDef", dto.getTdDef());
                    map.put("subAvg", dto.getSubAvg());
                    map.put("weightClass", dto.getWeightClass());
                    map.put("rankNum", dto.getRankNum());
                    map.put("total", dto.getTotal());
                    map.put("totalWins", dto.getTotalWins());
                    map.put("koTko", dto.getKoTko());
                    map.put("subWins", dto.getSubWins());
                    map.put("decWins", dto.getDecWins());
                    map.put("totalLosses", dto.getTotalLosses());
                    map.put("draws", dto.getDraws());
                    map.put("avgTime", dto.getAvgTime());
                    map.put("imageUrl", dto.getImageUrl());
                    return map;
                })
                .collect(Collectors.toList());

        long tAfterDbMap = System.nanoTime();

        long tBeforeJson = System.nanoTime();
        String json; // 데이터 준비
        try {
            json = objectMapper.writeValueAsString(mapPayload); // 데이터 직렬화 시작
        } catch (Exception e) {
            throw new RuntimeException("JSON 변환 오류 발생", e);
        }
        long tAfterJson = System.nanoTime();

        String pythonPath = "C:\\project\\TrendFighters.py";
        try {
            long tBeforeProc = System.nanoTime();
            ProcessBuilder processBuilder = new ProcessBuilder("python", "-u", pythonPath, scoreType);
            processBuilder.redirectErrorStream(false);
            processBuilder.environment().put("PYTHONIOENCODING", "UTF-8");
            Process process = processBuilder.start(); // 프로세스 시작

            StringBuilder errorBuilder = new StringBuilder();
            StringBuilder outputBuilder = new StringBuilder();

            Thread errorThread = new Thread(() -> {
                try (BufferedReader errorReader = new BufferedReader(
                        new InputStreamReader(process.getErrorStream(), "UTF-8"))) {
                    String line;
                    while ((line = errorReader.readLine()) != null) {
                        errorBuilder.append(line).append(System.lineSeparator());
                    }
                } catch (Exception ignored) {
                }
            });

            Thread outputThread = new Thread(() -> {
                try (BufferedReader bufferedReader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = bufferedReader.readLine()) != null) {
                        outputBuilder.append(line);
                    }
                } catch (Exception ignored) {
                }
            });

            errorThread.start();
            outputThread.start();

            try (OutputStream os = process.getOutputStream(); // java에서 python으로 데이터를 보낼 통로(stdin)
                 PrintWriter printWriter = new PrintWriter(os)) {
                printWriter.write(json); // 프로세스에 json 넣음
                printWriter.flush(); // 버퍼가 꽉 차지 않아도 바로 내보냄
            }

            boolean finished = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new RuntimeException("Python 프로세스 실행 시간 초과(15초)");
            }

            errorThread.join(2000);
            outputThread.join(2000);
            long tAfterProc = System.nanoTime(); // 파이썬 끝나고 시각 기록

            String errorResult = errorBuilder.toString().trim(); // stderr 내용
            String resultJson = outputBuilder.toString(); // stdout 결과 JSON
            int exitCode = process.exitValue(); // 종료 코드(정상 0)

            if (!errorResult.isEmpty()) { // stderr이 비어있지 않으면 java 로그에 에러/성능로그 출력
                System.err.println(errorResult);
            }
            if (exitCode != 0) { // 파이썬 종료 코드가 0이 아니면 예외 발생
                throw new RuntimeException("Python 실행 실패: " + errorResult);
            }

            long tBeforeParse = System.nanoTime();
            Map<String, List<FighterDTO>> resultMap = objectMapper.readValue( // stdout 결과 문자열을 Map으로 역직렬화
                    resultJson, new TypeReference<Map<String, List<FighterDTO>>>() {});
            long tAfterParse = System.nanoTime();

            double dbMapMs = (tAfterDbMap - tStart) / 1_000_000.0;
            double jsonMs = (tAfterJson - tBeforeJson) / 1_000_000.0;
            double procMs = (tAfterProc - tBeforeProc) / 1_000_000.0;
            double parseMs = (tAfterParse - tBeforeParse) / 1_000_000.0;
            double totalMs = (tAfterParse - tStart) / 1_000_000.0;

            System.out.printf(
                    "[java-%s] DB맵변환=%.2fms | JSON직렬화=%.2fms | 파이썬왕복=%.2fms | JSON파싱=%.2fms | 총 실행시간=%.2fms%n",
                    scoreType, dbMapMs, jsonMs, procMs, parseMs, totalMs
            );

            return resultMap; // 정상일 때 resultMap 반환

        } catch (Exception e) {
            System.err.println("❌ Python 통신 중 치명적인 오류: " + e.getMessage());
            throw new RuntimeException("파이썬 통계 데이터 로드 실패", e);
        }
    }

    // 3. 통계
    // 3-1. 핫 한 선수
    // 3-2. 차세대
    // 3-3. 불효자
    @Override
    public Map<String, List<FighterDTO>> trendBundle() {
        return fetchAllTrendFighters("ALL");
    }

    // 4. 지금 핫 한 선수
    // 4-1. 지구에서 가장 강한 인간: 헤비급 챔피언 조회
    @Override
    public List<FighterDTO> heavyChamp() {
        FighterEntity champ = fighterRepository.heavyChamp();
        if (champ != null) {
            return Collections.singletonList(FighterDTO.fromEntity(champ));
        }
        return Collections.emptyList();
    }

    // 4-2. 핫 이슈 선수: 승률이 가장 높은 선수 (상위 N명)
    @Override
    public List<FighterDTO> hotIssue(int limit) {
        List<FighterEntity> hotIssue = fighterRepository.hotIssue();

        return hotIssue.stream()
                .map(FighterDTO::fromEntity)
                .limit(limit)
                .collect(Collectors.toList());
    }

    // 4-3. 떠오르는 별: 승률이 높고 나이가 어린 선수 (상위 N명)
    @Override
    public List<FighterDTO> risingStar(int limit) {
        List<FighterEntity> risingStar = fighterRepository.risingStar();

        return risingStar.stream()
                .map(FighterDTO::fromEntity)
                .limit(limit)
                .collect(Collectors.toList());
    }

    // 디깅
    // 6. 디깅 카드
    private static final Map<String, String> DIGGING_CRITERIA = Map.of(
            "findDiggingQuickFinish", "속전속결",
            "findDiggingHighKnockout", "예절 주입기",
            "findDiggingHighSlpm", "빠른 손",
            "findDiggingHighSapm", "마조히스트",
            "findDiggingHighTdAcc", "대걸레",
            "findDiggingStunGun", "스턴건",
            "findDiggingHighWinRate", "모범생",
            "findDiggingLowWinRate", "양아치"
    );

    @Override
    public List<Map<String, Object>> digging() {
        Random random = new Random(); // 3개 씩 뽑아주는데 랜덤으로

        List<String> weightClass = fighterRepository.weightClass(); // 체급도 랜덤이라 체급 데이터 넣기
        if (weightClass.isEmpty()) return Collections.emptyList();

        List<String> criteriaKey = new ArrayList<>(DIGGING_CRITERIA.keySet());
        Collections.shuffle(criteriaKey);
        List<String> selectedCriteriaKey = criteriaKey.stream().limit(3).collect(Collectors.toList());

        List<Map<String, Object>> resultFighters = new ArrayList<>();

        for (String methodKey : selectedCriteriaKey) {
            try {
                String randomWeightClass = weightClass.get(random.nextInt(weightClass.size()));
                Method repositoryMethod = FighterRepository.class.getMethod(methodKey, String.class);
                List<FighterEntity> topFighters = (List<FighterEntity>) repositoryMethod.invoke(fighterRepository, randomWeightClass);

                if (!topFighters.isEmpty()) {

                    FighterEntity selectedFighter = topFighters.get(random.nextInt(topFighters.size()));
                    FighterDTO dto = FighterDTO.fromEntity(selectedFighter);

                    String criteriaName = DIGGING_CRITERIA.get(methodKey);

                    Map<String, Object> diggingResult = new HashMap<>();
                    diggingResult.put("fighter", dto);
                    diggingResult.put("criteriaName", criteriaName);

                    resultFighters.add(diggingResult);
                }
            } catch (Exception e) {
                System.err.println("디깅 카드 생성 실패 (Repository/Reflection 오류): " + methodKey + " - " + e.getMessage());
            }
        }

        return resultFighters;
    }

}