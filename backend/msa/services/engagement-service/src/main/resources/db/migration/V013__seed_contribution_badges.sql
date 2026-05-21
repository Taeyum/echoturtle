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
