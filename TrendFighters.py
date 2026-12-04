import sys
import json
import traceback
import pandas as pd

SCORE_TYPES = ['hotFighters', 'starFighters', 'alertFighters']

def calc_top_fighters(df, score_type):
    work_df = df.copy()

    if score_type == 'hotFighters':
        work_df['score'] = (work_df['slpm'] * 0.7) + (work_df['koTko'] * 0.3)
    elif score_type == 'starFighters':
        work_df['score'] = (work_df['tdAcc'] * 0.5) + (work_df['subAvg'] * 0.5)
    elif score_type == 'alertFighters':
        work_df['score'] = (work_df['sapm'] * -1.0) + (work_df['totalLosses'] * 0.5)
    else:
        return []

    top_fighters = work_df.sort_values(by='score', ascending=False).head(6)
    columns_to_drop = ['score'] if 'score' in top_fighters.columns else []
    return top_fighters.drop(columns=columns_to_drop).to_dict('records')

def calculate_all_trend_scores(fighters_list):
    try:
        df = pd.DataFrame(fighters_list)
    except Exception:
        return {k: [] for k in SCORE_TYPES}

    if df.empty:
        return {k: [] for k in SCORE_TYPES}

    fields_to_fill = ['slpm', 'koTko', 'tdAcc', 'subAvg', 'sapm', 'totalLosses']
    existing_fields = [field for field in fields_to_fill if field in df.columns]
    df[existing_fields] = df[existing_fields].fillna(0)

    return {
        score_type: calc_top_fighters(df, score_type)
        for score_type in SCORE_TYPES
    }

if __name__ == '__main__':
    try:
        input_data_json_str = sys.stdin.read()
        if not input_data_json_str:
            raise ValueError("No JSON data received from Java process.")

        input_data = json.loads(input_data_json_str)
        result_map = calculate_all_trend_scores(input_data)

        print(json.dumps(result_map))
        sys.exit(0)

    except Exception as e:
        print(json.dumps({
            "error_type": type(e).__name__,
            "error_message": str(e),
            "traceback": traceback.format_exc()
        }), file=sys.stderr)
        sys.exit(1)
