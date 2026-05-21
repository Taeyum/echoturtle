-- =====================================================
-- Echo Turtle Monolithic — Seed Data
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V16__seed_action_badges.sql
-- -----------------------------------------------------
DELETE FROM engagement_user_badge
WHERE badge_id IN (
    SELECT id
    FROM engagement_badge
    WHERE code IN ('BRONZE', 'SILVER', 'GOLD', 'PLATINUM')
);

DELETE FROM engagement_badge
WHERE code IN ('BRONZE', 'SILVER', 'GOLD', 'PLATINUM');

INSERT INTO engagement_badge (id, code, title, description, icon_url, point_threshold, created_at)
VALUES
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e501', 'FIRST_PARTICIPATION', '첫 참여', '첫 레이드 신청을 완료했어요.', '/badges/action/first-cleanup.png', 1, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e502', 'FIRST_VERIFICATION', '첫 인증', '첫 QR 인증을 완료했어요.', '/badges/action/first-qr-verified.png', 1, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e503', 'STEADY_HANDS', '꾸준한 손', 'QR 인증을 10회 달성했어요.', '/badges/action/dedicate-qr.png', 10, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e504', 'FIELD_MASTER', '현장 달인', 'QR 인증을 30회 달성했어요.', '/badges/action/master-qr.png', 30, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e505', 'CLEANUP_EXPERT', '정리 전문가', 'QR 인증을 50회 달성했어요.', '/badges/action/expert-qr.png', 50, NOW())
ON CONFLICT (code) DO UPDATE
SET title = EXCLUDED.title,
    description = EXCLUDED.description,
    icon_url = EXCLUDED.icon_url,
    point_threshold = EXCLUDED.point_threshold;


-- -----------------------------------------------------
-- source: V17__seed_consistency_badges.sql
-- -----------------------------------------------------
INSERT INTO engagement_badge (id, code, title, description, icon_url, point_threshold, created_at)
VALUES
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e506', 'FIRST_RUNNER', '첫 주자', 'QR 인증을 3일 연속 완료했어요.', '/badges/consistency/3days.png', 3, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e507', 'POWER_OF_CONSISTENCY', '꾸준함의 힘', 'QR 인증을 7일 연속 완료했어요.', '/badges/consistency/7days.png', 7, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e508', 'SEA_GUARDIAN', '바다 지킴이', 'QR 인증을 14일 연속 완료했어요.', '/badges/consistency/14days.png', 14, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e509', 'HABIT_COMPLETE', '습관 완성', 'QR 인증을 30일 연속 완료했어요.', '/badges/consistency/30days.png', 30, NOW())
ON CONFLICT (code) DO UPDATE
SET title = EXCLUDED.title,
    description = EXCLUDED.description,
    icon_url = EXCLUDED.icon_url,
    point_threshold = EXCLUDED.point_threshold;


-- -----------------------------------------------------
-- source: V18__seed_contribution_badges.sql
-- -----------------------------------------------------
INSERT INTO engagement_badge (id, code, title, description, icon_url, point_threshold, created_at)
VALUES
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e510', 'GROWTH_START', '성장 시작', '누적 포인트 100P를 달성했어요.', '/badges/contribution/100p.png', 100, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e511', 'CLEAN_WAVE', '청정 파도', '누적 포인트 300P를 달성했어요.', '/badges/contribution/300p.png', 300, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e512', 'BLUE_TIDE', '푸른 물결', '누적 포인트 700P를 달성했어요.', '/badges/contribution/700p.png', 700, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e513', 'SEA_PROTECTOR', '바다 수호자', '누적 포인트 1500P를 달성했어요.', '/badges/contribution/1500p.png', 1500, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e514', 'LEGENDARY_TURTLE', '전설의 거북이', '누적 포인트 3000P를 달성했어요.', '/badges/contribution/3000p.png', 3000, NOW())
ON CONFLICT (code) DO UPDATE
SET title = EXCLUDED.title,
    description = EXCLUDED.description,
    icon_url = EXCLUDED.icon_url,
    point_threshold = EXCLUDED.point_threshold;


-- -----------------------------------------------------
-- source: V19__seed_host_badges.sql
-- -----------------------------------------------------
INSERT INTO engagement_badge (id, code, title, description, icon_url, point_threshold, created_at)
VALUES
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e515', 'FIRST_HOST', '첫 주최', '시민 클린업 주최 보너스를 처음 획득했어요.', '/badges/host/first-contribution.png', 1, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e516', 'MEETUP_LEADER', '모임 리더', '시민 클린업 주최 보너스를 3회 획득했어요.', '/badges/host/leader.png', 3, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e517', 'COMMUNITY_MAKER', '커뮤니티 메이커', '시민 클린업 주최 보너스를 10회 획득했어요.', '/badges/host/community_maker.png', 10, NOW())
ON CONFLICT (code) DO UPDATE
SET title = EXCLUDED.title,
    description = EXCLUDED.description,
    icon_url = EXCLUDED.icon_url,
    point_threshold = EXCLUDED.point_threshold;


-- -----------------------------------------------------
-- source: V20__backfill_user_badges.sql
-- -----------------------------------------------------
WITH activity_counts AS (
    SELECT
        al.user_id,
        COUNT(*) FILTER (WHERE al.activity_type = 'PARTICIPATION_APPLIED') AS participation_applied_count,
        COUNT(*) FILTER (WHERE al.activity_type = 'PARTICIPATION_VERIFIED') AS participation_verified_count,
        COUNT(*) FILTER (WHERE al.activity_type = 'HOST_BONUS_AWARDED') AS host_bonus_awarded_count
    FROM engagement_activity_log al
    GROUP BY al.user_id
),
verified_days AS (
    SELECT
        al.user_id,
        ((al.occurred_at AT TIME ZONE 'Asia/Seoul')::date) AS activity_date
    FROM engagement_activity_log al
    WHERE al.activity_type = 'PARTICIPATION_VERIFIED'
    GROUP BY al.user_id, ((al.occurred_at AT TIME ZONE 'Asia/Seoul')::date)
),
verified_streak_groups AS (
    SELECT
        vd.user_id,
        vd.activity_date,
        vd.activity_date - (ROW_NUMBER() OVER (PARTITION BY vd.user_id ORDER BY vd.activity_date))::integer AS streak_group
    FROM verified_days vd
),
verified_streaks AS (
    SELECT
        vsg.user_id,
        MAX(vsg.streak_length) AS max_verified_streak_days
    FROM (
        SELECT
            user_id,
            streak_group,
            COUNT(*) AS streak_length
        FROM verified_streak_groups
        GROUP BY user_id, streak_group
    ) vsg
    GROUP BY vsg.user_id
),
progress AS (
    SELECT
        u.id AS user_id,
        COALESCE(t.total_points, 0) AS total_points,
        COALESCE(ac.participation_applied_count, 0) AS participation_applied_count,
        COALESCE(ac.participation_verified_count, 0) AS participation_verified_count,
        COALESCE(vs.max_verified_streak_days, 0) AS max_verified_streak_days,
        COALESCE(ac.host_bonus_awarded_count, 0) AS host_bonus_awarded_count
    FROM users u
    LEFT JOIN engagement_turtle t ON t.user_id = u.id
    LEFT JOIN activity_counts ac ON ac.user_id = u.id
    LEFT JOIN verified_streaks vs ON vs.user_id = u.id
),
eligible_badges AS (
    SELECT p.user_id, b.id AS badge_id
    FROM progress p
    JOIN engagement_badge b
      ON (b.code = 'FIRST_PARTICIPATION' AND p.participation_applied_count >= 1)
      OR (b.code = 'FIRST_VERIFICATION' AND p.participation_verified_count >= 1)
      OR (b.code = 'STEADY_HANDS' AND p.participation_verified_count >= 10)
      OR (b.code = 'FIELD_MASTER' AND p.participation_verified_count >= 30)
      OR (b.code = 'CLEANUP_EXPERT' AND p.participation_verified_count >= 50)
      OR (b.code = 'FIRST_RUNNER' AND p.max_verified_streak_days >= 3)
      OR (b.code = 'POWER_OF_CONSISTENCY' AND p.max_verified_streak_days >= 7)
      OR (b.code = 'SEA_GUARDIAN' AND p.max_verified_streak_days >= 14)
      OR (b.code = 'HABIT_COMPLETE' AND p.max_verified_streak_days >= 30)
      OR (b.code = 'GROWTH_START' AND p.total_points >= 100)
      OR (b.code = 'CLEAN_WAVE' AND p.total_points >= 300)
      OR (b.code = 'BLUE_TIDE' AND p.total_points >= 700)
      OR (b.code = 'SEA_PROTECTOR' AND p.total_points >= 1500)
      OR (b.code = 'LEGENDARY_TURTLE' AND p.total_points >= 3000)
      OR (b.code = 'FIRST_HOST' AND p.host_bonus_awarded_count >= 1)
      OR (b.code = 'MEETUP_LEADER' AND p.host_bonus_awarded_count >= 3)
      OR (b.code = 'COMMUNITY_MAKER' AND p.host_bonus_awarded_count >= 10)
)
INSERT INTO engagement_user_badge (id, user_id, badge_id, awarded_at)
SELECT
    (
        SUBSTRING(md5(eb.user_id::text || ':' || eb.badge_id::text), 1, 8) || '-' ||
        SUBSTRING(md5(eb.user_id::text || ':' || eb.badge_id::text), 9, 4) || '-' ||
        SUBSTRING(md5(eb.user_id::text || ':' || eb.badge_id::text), 13, 4) || '-' ||
        SUBSTRING(md5(eb.user_id::text || ':' || eb.badge_id::text), 17, 4) || '-' ||
        SUBSTRING(md5(eb.user_id::text || ':' || eb.badge_id::text), 21, 12)
    )::uuid AS id,
    eb.user_id,
    eb.badge_id,
    NOW()
FROM eligible_badges eb
LEFT JOIN engagement_user_badge ub
       ON ub.user_id = eb.user_id
      AND ub.badge_id = eb.badge_id
WHERE ub.id IS NULL
ON CONFLICT (user_id, badge_id) DO NOTHING;

