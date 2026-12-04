package com.example.ufc.Repository; // 패키지명은 소문자 관례에 맞춰 수정

import com.example.ufc.Entity.FighterEntity; // 👈 Entity 이름 import
import org.apache.ibatis.annotations.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FighterRepository extends JpaRepository<FighterEntity, String> {

    Optional<FighterEntity> findByName(String name);

    List<FighterEntity> findByWeightClass(String weightClass);

    // 지금 핫 한 선수
    // 1. 가장 강한 인간
    @Query(value = "SELECT * FROM FIGHTER " +
            "WHERE WEIGHT_CLASS = 'Heavyweight' " +
            "AND RANK_NUM = 'C'",
            nativeQuery = true)
    FighterEntity heavyChamp(); //heavyChamp(): 체급(WEIGHT_CLASS)이 'Heavyweight'이고 랭킹(RANK_NUM)이 'C'인 챔피언 선수 1명을 조회한다.

    // 2. 핫 이슈 선수
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.*, (WINS * 1.0 / TOTAL) AS WIN_RATE " +
            "    FROM FIGHTER " +
            "    WHERE TOTAL > 0 " +
            "    ORDER BY WIN_RATE DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> hotIssue(); // 경기 수(TOTAL > 0)가 있는 선수 중 승률(WINS * 1.0 / TOTAL) 내림차순 상위 6명을 뽑는다.

    // 3. 라이징 스타
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.*, (WINS * 1.0 / TOTAL) AS WIN_RATE " +
            "    FROM FIGHTER " +
            "    WHERE TOTAL > 0 " +
            "    ORDER BY WIN_RATE DESC, TOTAL ASC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> risingStar(); // 경기 수가 있는 선수 중 승률 내림차순 + 총 경기 수 오름차순(TOTAL ASC, 적은 전적으로 높은 승률을 낸 경우 우선) 기준으로 상위 6명을 뽑는다.

    // 디깅
    // 1. 속전속결 (짧은 평균 경기 시간) - ASC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.* " +
            "    FROM FIGHTER " +
            "    WHERE AVG_TIME IS NOT NULL " +
            "      AND AVG_TIME > 0 " +
            "      AND AVG_TIME <= 450 " +
            "    ORDER BY AVG_TIME ASC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingQuickFinish(@Param("weightClass") String weightClass); //평균 300초 이하의 경기 시간을 가진 선수가 헤비급 제외 너무 제한 적이라 속전속결 로직만 체급 제한 해제 + 450초로 상향

    // 2. 예절 주입기 (높은 KO/TKO 횟수) - DESC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.* " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND KO_TKO > 0 " +
            "    ORDER BY KO_TKO DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingHighKnockout(@Param("weightClass") String weightClass);

    // 3. 빠른 손 (높은 SLPM) - DESC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.* " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND SLPM IS NOT NULL " +
            "    ORDER BY SLPM DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingHighSlpm(@Param("weightClass") String weightClass);

    // 4. 마조히스트 (높은 SAPM) - DESC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.* " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND SAPM IS NOT NULL " +
            "    ORDER BY SAPM DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingHighSapm(@Param("weightClass") String weightClass);

    // 5. 대걸레 (높은 TD ACC) - DESC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.* " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND TDACC IS NOT NULL " +
            "    ORDER BY TDACC DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingHighTdAcc(@Param("weightClass") String weightClass);

    // 6. 스턴건 (높은 KO/TKO 횟수) - DESC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.* " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND KO_TKO > 0 " +
            "    ORDER BY KO_TKO DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingStunGun(@Param("weightClass") String weightClass);

    // 7. 모범생 (높은 승률) - DESC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.*, (WINS * 1.0 / TOTAL) AS WIN_RATE " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND TOTAL > 0 " +
            "    ORDER BY WIN_RATE DESC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingHighWinRate(@Param("weightClass") String weightClass);

    // 8. 양아치 (낮은 승률) - ASC
    @Query(value = "SELECT * FROM (" +
            "    SELECT FIGHTER.*, (WINS * 1.0 / TOTAL) AS WIN_RATE " +
            "    FROM FIGHTER " +
            "    WHERE WEIGHT_CLASS = :weightClass AND TOTAL > 0 " +
            "    ORDER BY WIN_RATE ASC" +
            ") WHERE ROWNUM <= 6",
            nativeQuery = true)
    List<FighterEntity> findDiggingLowWinRate(@Param("weightClass") String weightClass);

    // 체급 목록을 가져오기 위한 쿼리 (디깅 랜덤 체급 선택에 사용)
    @Query(value = "SELECT DISTINCT WEIGHT_CLASS FROM FIGHTER WHERE WEIGHT_CLASS IS NOT NULL",
            nativeQuery = true)
    List<String> weightClass();

    @Query(value = """
    SELECT *
    FROM (
        SELECT f.*,
               ROW_NUMBER() OVER (
                   ORDER BY
                       CASE
                           WHEN f.RANK_NUM = 'C' THEN 0
                           ELSE 1
                       END,
                       CASE
                           WHEN f.RANK_NUM = 'C' THEN 0
                           ELSE TO_NUMBER(f.RANK_NUM)
                       END
               ) AS rn
        FROM FIGHTER f
        WHERE f.WEIGHT_CODE = :weightCode
          AND (
              f.RANK_NUM = 'C'
              OR REGEXP_LIKE(f.RANK_NUM, '^(1|2|3|4|5|6|7|8|9|10)$')
          )
    )
    ORDER BY rn
    """,
            nativeQuery = true)
    List<FighterEntity> findByWeightCode(@Param("weightCode") int weightCode); //체급 데이터 가져올 때 챔피언 포함한 11명의 리스트 만듦

    @Query("SELECT f FROM FighterEntity f WHERE f.rankNum = 'C'")
    List<FighterEntity> champions();

    @Query(value = "SELECT * FROM ( " +
            "  SELECT a.*, ROWNUM AS rnum FROM ( " +
            "    SELECT * FROM FIGHTER " +
            "    WHERE NAME LIKE '%' || :keyword || '%' " +
            "    ORDER BY NAME ASC " +
            "  ) a WHERE ROWNUM <= :#{#pageable.offset + #pageable.pageSize} " +
            ") WHERE rnum > :#{#pageable.offset} --",
            countQuery = "SELECT count(*) FROM FIGHTER WHERE NAME LIKE '%' || :keyword || '%'",
            nativeQuery = true)
    Page<FighterEntity> findFighter(@Param("keyword") String keyword, Pageable pageable); //keyword에 포함된 이름의 선수들을 asc로 정렬
    // -> IntegratedSearchServiceImp
}