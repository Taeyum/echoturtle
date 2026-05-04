ALTER TABLE engagement_ranking_weekly_snapshot
    RENAME TO engagement_cumulative_ranking_snapshot;

ALTER TABLE engagement_cumulative_ranking_snapshot
    RENAME COLUMN week_start TO snapshot_date;

ALTER INDEX ranking_weekly_points_idx
    RENAME TO cumulative_ranking_snapshot_points_idx;
