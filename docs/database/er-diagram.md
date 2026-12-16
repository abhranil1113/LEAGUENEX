# Entity-Relationship Diagram

```mermaid
erDiagram
    organizations ||--o{ leagues : owns
    organizations ||--o{ clubs : owns
    sports ||--o{ sport_rulesets : defines
    sports ||--o{ leagues : governs
    leagues ||--o{ seasons : contains
    leagues ||--o{ competitions : hosts
    clubs ||--o{ teams : fields
    teams ||--o{ competition_teams : enters
    athletes ||--o{ athlete_registrations : submits
    athletes ||--o{ player_contracts : signs
    athletes ||--o{ player_transfers : moves
    venues ||--o{ fixtures : hosts
    fixtures ||--|| matches : materializes
    matches ||--o{ match_events : records
    matches ||--o| match_results : produces
    competitions ||--o{ competition_standings : ranks
```
