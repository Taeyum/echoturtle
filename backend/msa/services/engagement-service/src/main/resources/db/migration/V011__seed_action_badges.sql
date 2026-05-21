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
