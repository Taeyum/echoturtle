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
