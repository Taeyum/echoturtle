Badge icon assets live here.

Recommended storage rule:
- Keep built-in badge icons in `frontend/public/badges`.
- Store `icon_url` in the DB as a public-relative path such as `/badges/action/first-participation.png`.
- Use lowercase kebab-case file names.
- Group icons by badge category.

Directory layout:
- `action/`
- `consistency/`
- `contribution/`
- `host/`

Suggested file mapping:

Action badges
- `FIRST_PARTICIPATION` -> `/badges/action/first-cleanup.png`
- `FIRST_VERIFICATION` -> `/badges/action/first-qr-verified.png`
- `STEADY_HANDS` -> `/badges/action/dedicate-qr.png`
- `FIELD_MASTER` -> `/badges/action/master-qr.png`
- `CLEANUP_EXPERT` -> `/badges/action/expert-qr.png`

Consistency badges
- `FIRST_RUNNER` -> `/badges/consistency/3days.png`
- `POWER_OF_CONSISTENCY` -> `/badges/consistency/7days.png`
- `SEA_GUARDIAN` -> `/badges/consistency/14days.png`
- `HABIT_COMPLETE` -> `/badges/consistency/30days.png`

Contribution badges
- `GROWTH_START` -> `/badges/contribution/100p.png`
- `CLEAN_WAVE` -> `/badges/contribution/300p.png`
- `BLUE_TIDE` -> `/badges/contribution/700p.png`
- `SEA_PROTECTOR` -> `/badges/contribution/1500p.png`
- `LEGENDARY_TURTLE` -> `/badges/contribution/3000p.png`

Host badges
- `FIRST_HOST` -> `/badges/host/first-contribution.png`
- `MEETUP_LEADER` -> `/badges/host/leader.png`
- `COMMUNITY_MAKER` -> `/badges/host/community_maker.png`
