import time
import sys
import json
import traceback
py_t0 = time.perf_counter()
import pandas as pd
py_t1 = time.perf_counter()

SCORE_TYPES = ['hotFighters', 'starFighters', 'alertFighters']

def calc_top_fighters(df, score_type):
    # score_type 호출마다 새로 만들어서 진행해 반환
    work_df = df.copy()

    if score_type == 'hotFighters':
        work_df['score'] = (work_df['slpm'] * 0.7) + (work_df['koTko'] * 0.3)
    elif score_type == 'starFighters':
        work_df['score'] = (work_df['tdAcc'] * 0.5) + (work_df['subAvg'] * 0.5)
    elif score_type == 'alertFighters':
        work_df['score'] = (work_df['sapm'] * -1.0) + (work_df['totalLosses'] * 0.5)
    else:
        return []

    # 상위 6명 뽑은 뒤 그중 랜덤 3명 추출 (6명 미만이면 있는 만큼만)
    top_fighters = work_df.sort_values(by='score', ascending=False).head(6)
    picked_fighters = top_fighters.sample(n=min(3, len(top_fighters)))
    
    # 지워야 할 컬럼들 (picked_fighters 기준으로 삭제)
    columns_to_drop = ['score'] if 'score' in picked_fighters.columns else []
    # 컬럼 삭제 후 깔끔하게 반환
    return picked_fighters.drop(columns=columns_to_drop).to_dict('records')

def calculate_all_trend_scores(fighters_list):
    try:
        df = pd.DataFrame(fighters_list)
        # 넘어온 json이 없으면 {"hotFighters": [], "starFighters": [], "alertFighters": []})"를
        # 만들어서 java 쪽으로 반환
    except Exception:
        return {k: [] for k in SCORE_TYPES}

    # 넘어온 리스트가 비어있을 때
    if df.empty:
        return {k: [] for k in SCORE_TYPES}

    # 필요한 컬럼 명시된 변수
    fields_to_fill = ['slpm', 'koTko', 'tdAcc', 'subAvg', 'sapm', 'totalLosses']
    # 명시된 컬럼만 사용하기 위해 existing_fields 변수 안에 전처리
    existing_fields = [field for field in fields_to_fill if field in df.columns]
    # 골라낸 열에 결측치가 있다면 0으로
    df[existing_fields] = df[existing_fields].fillna(0)

    return {
        score_type: calc_top_fighters(df, score_type)
        for score_type in SCORE_TYPES
    }

if __name__ == '__main__':
    try:
        caller_type = sys.argv[1] if len(sys.argv) > 1 else "all"
        
        py_t2 = time.perf_counter()
        input_data_json_str = sys.stdin.read()
        # json 없으면 예외
        if not input_data_json_str:
            raise ValueError("No JSON data received from Java process.")

        # 받아온 json 역직렬화해서 풀어줌
        input_data = json.loads(input_data_json_str)
        py_t3 = time.perf_counter()
        
        # json 보내기
        py_t4 = time.perf_counter()
        result_map = calculate_all_trend_scores(input_data)
        py_t5 = time.perf_counter()

        fighter_count = len(input_data) if isinstance(input_data, list) else 0

        print(
            f"[Python-{caller_type}] 선수={fighter_count}명 | "
            f"판다스로딩={(py_t1 - py_t0) * 1000:.2f}ms | "
            f"Json파싱={(py_t3 - py_t2) * 1000:.2f}ms | "
            f"연산={(py_t5 - py_t4) * 1000:.2f}ms",
            file=sys.stderr
        )

        # json.dumps로 json화, print로 표준 출력으로 내보냄
        print(json.dumps(result_map))
        sys.exit(0)

    except Exception as e:
        print(json.dumps({
            "error_type": type(e).__name__,
            "error_message": str(e),
            "traceback": traceback.format_exc()
        }), file=sys.stderr)
        sys.exit(1)
