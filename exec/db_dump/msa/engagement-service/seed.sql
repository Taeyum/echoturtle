-- =====================================================
-- MSA engagement-service — Seed Data
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V011__seed_action_badges.sql
-- -----------------------------------------------------
DELETE FROM engagement.user_badges
WHERE badge_id IN (
    SELECT id
    FROM engagement.badges
    WHERE code IN ('BRONZE', 'SILVER', 'GOLD', 'PLATINUM')
);

DELETE FROM engagement.badges
WHERE code IN ('BRONZE', 'SILVER', 'GOLD', 'PLATINUM');

INSERT INTO engagement.badges (id, code, title, description, icon_url, point_threshold, created_at)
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
-- source: V012__seed_consistency_badges.sql
-- -----------------------------------------------------
INSERT INTO engagement.badges (id, code, title, description, icon_url, point_threshold, created_at)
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
-- source: V013__seed_contribution_badges.sql
-- -----------------------------------------------------
INSERT INTO engagement.badges (id, code, title, description, icon_url, point_threshold, created_at)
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
-- source: V014__seed_host_badges.sql
-- -----------------------------------------------------
INSERT INTO engagement.badges (id, code, title, description, icon_url, point_threshold, created_at)
VALUES
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e515', 'FIRST_HOST', '첫 주최', '시민 클린업 주최 보너스를 처음 획득했어요.', '/badges/host/first-contribution.png', 1, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e516', 'MEETUP_LEADER', '모임 리더', '시민 클린업 주최 보너스를 3회 획득했어요.', '/badges/host/leader.png', 3, NOW()),
    ('f6aab468-3b48-4f7d-9a19-4d1b5221e517', 'COMMUNITY_MAKER', '커뮤니티 메이커', '시민 클린업 주최 보너스를 10회 획득했어요.', '/badges/host/community_maker.png', 10, NOW())
ON CONFLICT (code) DO UPDATE
SET title = EXCLUDED.title,
    description = EXCLUDED.description,
    icon_url = EXCLUDED.icon_url,
    point_threshold = EXCLUDED.point_threshold;

