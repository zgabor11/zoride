# ZoRide architecture

## Components

```mermaid
flowchart LR
  subgraph Watch["Garmin watch"]
    A["watch/app (live app)"]
    W["watch/widget (weekly summary)"]
  end
  subgraph Phone["Android app (app.zoride)"]
    UI["ui: Compose screens"]
    REC["record: service, track, sensors"]
    LINK["watch: Connect IQ link"]
    DATA["data: store, import, backup"]
    MODEL["model: pure calculations"]
    MAP["map, route"]
    CLOUD["garmin, ai"]
  end
  A <--> LINK
  LINK --> W
  UI --> DATA
  UI --> MODEL
  UI --> MAP
  REC --> DATA
  REC --> LINK
  DATA --> HC[(Health Connect)]
  DATA --> FILES[(Files on the phone)]
  MAP --> OSM[Map tile servers]
  REC --> METEO[Open-Meteo]
  CLOUD --> GARMIN[Garmin API]
  CLOUD --> CLAUDE[Claude API]
```

## Packages

| Package | Contents |
|---|---|
| `app.zoride` | `MainActivity`, `PrivacyActivity` |
| `model` | workouts, merging, metrics, power, recovery (no Android UI) |
| `data` | storage, import, FIT, Health Connect, backup, settings |
| `record` | foreground service, GPS track, auto pause, sensors |
| `watch` | Connect IQ link, live protocol, weekly summary |
| `route`, `map` | GPX, follower, climb profile, tiles, map drawing |
| `garmin`, `ai` | optional online services |
| `ui` (`home`, `record`, `detail`, `charts`) | screens |

## Process: from ride to analysis

```mermaid
flowchart TD
  S([Start]) --> P[Phone records GPS and sensors]
  S --> G[Watch records heart rate and its own FIT]
  G -- live values --> P
  P -- route, distance, settings --> G
  P --> F[Stop: FIT file and summary saved]
  I[Health Connect, Garmin, file import] --> M[Merge duplicates]
  F --> M --> J[(Activity log)]
  J --> C[Charts, records, load, weekly plan]
  C -. on request .-> AI[AI coach]
  G -- Save --> GC[Garmin Connect]
```

## Activity: recording

```mermaid
stateDiagram-v2
  [*] --> Ready
  Ready --> Recording: Start
  Recording --> Paused: Pause
  Recording --> AutoPaused: below speed limit
  AutoPaused --> Recording: moving again
  Paused --> Recording: Resume
  Recording --> Saved: Stop
  Paused --> Saved: Stop
  Recording --> Recovered: app was killed
  Recovered --> Saved: saved at next start
  Saved --> [*]
```

## Use cases

```mermaid
flowchart LR
  U((Rider))
  U --> R[Record a ride]
  U --> N[Follow a GPX route]
  U --> L[Browse and analyse activities]
  U --> I[Import old data]
  U --> B[Back up and restore]
  U --> K[Ask the AI coach]
```
