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
