from typing import Optional
from fastapi import FastAPI
from pydantic import BaseModel, Field

app = FastAPI()

# 1.설정값 정의
# [중요] 이 값들은 Spring(TotalPredictionServiceImpl)의 상수와 반드시 같아야 함
#        (이 서버가 꺼졌을 때 Java가 같은 수식으로 직접 계산하기 때문)

# AI 점수의 "가치"를 투표 몇 표로 볼 것인가
# 클수록 AI를 오래 신뢰하고, 작을수록 유저 투표를 빨리 반영함
# 예) 20이면 투표가 20표 쌓였을 때 AI:유저 = 50:50
PRIOR_STRENGTH = 20.0

# 유저 의견이 최종 점수에 반영되는 최대 비율 (0.6 = 60%)
# 투표가 아무리 많아도 AI 점수는 최소 40% 유지 (팬덤 쏠림, 인기 편향 방지)
MAX_USER_WEIGHT = 0.6


# 2.입력 데이터 형식 정의 (Spring이 보내는 JSON)
class PredictionRequest(BaseModel):
    # AI가 예측한 선수1 승률 (0~1)
    # AI 서버 호출이 실패하면 Spring이 null을 보낼 수 있으므로 Optional로 선언
    ai_score: Optional[float] = Field(None, ge=0, le=1)

    # 선수1에게 투표한 비율 (0~1)
    # 투표가 0표일 때 Spring이 0.5를 보내지만, 의미 없는 값이라 아래 로직에서 걸러냄
    user_rate: float = Field(..., ge=0, le=1)

    # 총 투표 수 (선수1 + 선수2)
    # Spring이 double로 보내므로 int가 아니라 float으로 받음
    total_votes: float = Field(..., ge=0)


# 3.신뢰도 등급 함수
# 총 투표 수를 보고 유저 투표 결과를 얼마나 믿을 수 있는지 등급으로 반환
# (화면 표시용, 나중에 학습 데이터에서 신뢰도 낮은 행을 제외할 때도 사용)
def confidence_of(total: float) -> str:
    if total <= 0:  return "NONE"    # 투표 없음
    if total < 10:  return "LOW"     # 1~9표: 표본이 너무 적음
    if total < 30:  return "MEDIUM"  # 10~29표: 참고할 만함
    return "HIGH"                    # 30표 이상: 충분히 신뢰 가능


# 4.예측 API
@app.post("/predict")
async def predict(req: PredictionRequest):
    # Spring에서 받은 데이터를 짧은 변수명으로 꺼냄
    ai, user, total = req.ai_score, req.user_rate, req.total_votes

    # 1) 투표 없음
    # 유저 정보가 없으니 AI 점수만 사용 (AI도 없으면 0.5 = 정보 없음)
    if total <= 0:
        return {"combined_score": ai if ai is not None else 0.5,
                "user_weight": 0.0, "confidence": "NONE"}

    # 유저 비중(w) 계산 : 투표가 쌓일수록 0에서 1로 서서히 커짐
    # 1표 4.8% / 5표 20% / 10표 33% / 20표 50% / 30표 60% / 100표 83%
    w = total / (total + PRIOR_STRENGTH)

    # 2) AI 점수 없음 (Flask 서버 장애, 선수 데이터 없음 등)
    # 0.5(정보 없음)를 기준으로 유저 투표를 반영
    # 유저 투표가 유일한 정보이므로 상한(MAX_USER_WEIGHT)을 적용하지 않음
    if ai is None:
        return {"combined_score": 0.5 * (1 - w) + user * w,
                "user_weight": w, "confidence": confidence_of(total)}

    # 3) 일반 (AI 있음 + 투표 있음)
    # 유저 비중은 최대 60%까지만 허용
    w = min(MAX_USER_WEIGHT, w)

    # 가중 평균 : AI와 유저를 (1-w) : w 비율로 섞음
    # 예) AI 0.7, 유저 0.4, w=0.5 -> 0.7*0.5 + 0.4*0.5 = 0.55
    return {"combined_score": ai * (1 - w) + user * w,
            "user_weight": w, "confidence": confidence_of(total)}


# 서버 실행 명령어: uvicorn main:app --reload  (파일명이 main.py일 때)
# 서버 실행
if __name__ == "__main__":
    import uvicorn
    # 실행 버튼(▶)만 누르면 8000번 포트에서 서버가 시작됩니다.
    uvicorn.run(app, host="0.0.0.0", port=8000)
