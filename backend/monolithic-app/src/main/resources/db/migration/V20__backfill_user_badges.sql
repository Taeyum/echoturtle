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
