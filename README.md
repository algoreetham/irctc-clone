# 🚆 IRCTC Next-Generation Multi-Modal Transit Portal & 3D LHB Coach Studio

<div align="center">

[![Live on Vercel](https://img.shields.io/badge/Live%20Portal-Vercel%20Production-000000?style=for-the-badge&logo=vercel&logoColor=white)](https://irctcclone.vercel.app)
[![Java 21 LTS](https://img.shields.io/badge/Java-21%20LTS-007396?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Python 3.12 Serverless](https://img.shields.io/badge/Python-3.12%20Vercel%20API-3776AB?style=for-the-badge&logo=python&logoColor=white)](api/index.py)
[![Three.js glTF 2.0](https://img.shields.io/badge/3D%20Coaches-Three.js%20%2B%20GLB%20PBR-F4721E?style=for-the-badge&logo=three.js&logoColor=white)](https://irctcclone.vercel.app/coach-3d-preview.html?v=4)
[![SQLite Network](https://img.shields.io/badge/Catalog-8%2C990%20Stations%20%7C%205%2C186%20Trains-003B57?style=for-the-badge&logo=sqlite&logoColor=white)](data/railway.db)
[![Test Suite](https://img.shields.io/badge/Automated%20Tests-201%20%2B%2010%20EdgeCase%20PASS-0f8a3c?style=for-the-badge&logo=checkmarx&logoColor=white)](#-automated-verification-suite)

<p align="center">
  <strong>An all-India multi-modal travel &amp; e-ticketing platform featuring 8,990+ railway stations, 5,186+ scheduled trains, sub-100ms 1-interchange rail routing, sculpted first-person 3D LHB coach interiors (<code>.glb</code> PBR), flights, upper/lower-deck buses, Dijkstra metro routing across 8 cities, area-zoned OpenStreetMap/OSRM cabs, an end-to-end Vacation Studio, and Ask DISHA 2.0 — deployed live on Vercel and backed locally by Java 21 / Spring Boot 3.3.</strong>
</p>

[Live Portal ↗](https://irctcclone.vercel.app) • [3D Coach Studio ↗](https://irctcclone.vercel.app/coach-3d-preview.html?v=4) • [Architecture](#-system-architecture) • [3D GLB Coaches](#-first-person-3d-lhb-coach-walk-through--glb-studio) • [Multi-Modal Suite](#-6-mode-transit--vacation-suite) • [Quick Start](#-quick-start--deployment) • [API Reference](#-rest-api-documentation)

</div>

---

> [!NOTE]  
> **Academic & Engineering Simulation Notice:**  
> Originally built for **Alliance University B.Tech Computer Science & Engineering (`E1CSA25306 — Programming in Java`)** and expanded into a full-stack multi-modal transit portal. Simulates real-world Indian Railways schedules, berth layouts, Tatkal queue contention, multi-modal seat maps, and dynamic vacation itineraries using curated open-source datasets without processing live payments.

---

## 📑 Table of Contents
1. [Recent Major Upgrades](#-recent-major-upgrades)
2. [First-Person 3D LHB Coach Walk-Through & GLB Studio](#-first-person-3d-lhb-coach-walk-through--glb-studio)
3. [6-Mode Transit & Vacation Suite](#-6-mode-transit--vacation-suite)
4. [All-India Multi-Modal SQLite Dataset](#-all-india-multi-modal-sqlite-dataset)
5. [System Architecture](#-system-architecture)
6. [Object-Oriented Domain Design](#-object-oriented-domain-design)
7. [Repository Structure](#-repository-structure)
8. [Quick Start & Deployment](#-quick-start--deployment)
9. [Automated Verification Suite](#-automated-verification-suite)
10. [REST API Documentation](#-rest-api-documentation)
11. [Academic Course Outcomes (`E1CSA25306`)](#-academic-course-outcomes-e1csa25306)
12. [Author & License](#-author--license)

---

## ✨ Recent Major Upgrades

* **Clear-Glass Editorial Redesign & Two-Slide Flow:** Replaced heavy landing-page 3D scenes with a sleek Cream (`#E9D9CA`), Slate (`#4D6080`), and Vivid Orange (`#F4721E`) clear-glass interface. Every travel mode separates clean **Slide 1 (Search)** from **Slide 2 (Dedicated Live Results)**, keeping `0` WebGL canvases on the landing screen.
* **Production Vercel Serverless + Static CDN Deployment:** Added [`api/index.py`](api/index.py) (zero-dependency Python 3.12 stdlib HTTP handler querying `data/railway.db`) and [`vercel.json`](vercel.json) so the entire multi-modal portal and binary `.glb` 3D coach models run live at **[irctcclone.vercel.app](https://irctcclone.vercel.app)**.
* **Sculpted 3D LHB Coach Interior `.glb` Pipeline:** Replaced flat geometric blocks with six procedural **glTF 2.0 (`.glb`)** coach bay assemblies (`1A`, `2A`, `3A`, `SL`, `CC`, `GS`) featuring embedded procedural PBR textures, `2.24m` true-scale compartment partitions flush with padded backrests, solid-capped beveled cushions, open barred windows vs. sealed AC glass, pleated curtains, spinning caged ceiling fans, and click-in-3D raycasting.
* **All-India 8,990-Station & 5,186-Train Timetable Network:** Upgraded from 4 demo trains to a normalized 13 MB SQLite graph (`data/railway.db`) with strict running-day schedule checks, 24-hour IRCTC timings, corridor/segment filtering, and automatic **1-Interchange (2-leg)** train discovery when direct trains are scarce.
* **Isolated Background AI Lab Console (`AI Live`):** Moved Tatkal Rush Swarm telemetry, live Seat Availability grid, Waiting List monitor, PNR inspector, Booking History, and Academic Rubrics cleanly behind the top-bar **`AI Live`** pill so passenger booking workflows stay distraction-free.
* **201-Assertion System Suite + 10-Group Edge-Case Runner:** Expanded [`AutomatedTestRunner`](src/railway/test/AutomatedTestRunner.java), [`ExpandedSystemTestSuite`](src/railway/test/ExpandedSystemTestSuite.java), and [`EdgeCaseUnitTestRunner`](src/railway/test/EdgeCaseUnitTestRunner.java) to verify 2-decimal `SleeperTicket`/`GeneralTicket` fare rounding, `AllocatedSeat`/`Quota`/`DivyangPassenger`/`VandeBharatTicket`/`StationStop`/`TrainSchedule`/`Train`/`Booking` helpers, `FareCalculatorService` standard-vs-concession savings, `BookingService` quota & cancellation-rate metrics, `CancellationPolicy` flat-fee checks, `BookingRepository` defaults (`countByTrainNumber`, `findActiveBookings`, `totalRefundsIssued`), `JsonUtil` schedule & train-network stats serializers with Spring REST parity (`/api/trains/{number}/schedule`, `/api/trains/{number}/live`, `/api/bookings/stats`), DISHA waiting-list/station/full-trains/superfast intents, plus live schedule progress bar, Latest PNR quick lookup, and modal accessibility polish.

---

## 🚋 First-Person 3D LHB Coach Walk-Through & GLB Studio

Clicking **`🎟️ Select Seats`** on any train card opens a synchronized **split-screen booking workspace**: a continuous `#1..#N` coach carriage floorplan on the left and a live **Three.js PBR (`GLTFLoader` + `RoomEnvironment` + `ACESFilmicToneMapping` + `PCFSoftShadowMap`)** first-person walk-through on the right.

* **Standalone 3D Studio Preview:** Inspect every class in 360° orbit, corridor view, or bay eye-level at **[`/coach-3d-preview.html?v=4`](https://irctcclone.vercel.app/coach-3d-preview.html?v=4)** or download the raw `.glb` assets directly.
* **Class-Accurate Interior Models (`src/railway/web/static/assets/models/`):**

| Class | Asset File | Seats / Coach | Architectural Interior Highlights |
| :--- | :--- | :---: | :--- |
| **`1A` First AC** | [`lhb_1a.glb`](src/railway/web/static/assets/models/lhb_1a.glb) | `24` | Private teak-wood laminate coupe pocket doorway, vanity mirror, pleated orange silk curtains, burgundy diamond-quilted 2-tier berths + white pillows, gooseneck reading lamps, bottle cages & snack tables |
| **`2A` Second AC** | [`lhb_2a.glb`](src/railway/web/static/assets/models/lhb_2a.glb) | `52` | Royal sapphire quilted 2-tier main & side berths, pleated aisle and window privacy curtains under aluminum cornices, sealed tinted AC windows with roller blinds, no middle berth |
| **`3A` / `3E` 3-Tier AC** | [`lhb_3a.glb`](src/railway/web/static/assets/models/lhb_3a.glb) | `72` / `80` | Cobalt pebbled rexine 3-tier berths (`LB`/`MB`/`UB`/`SL`/`SU`) flush against `2.24m` bulkhead walls, diagonal chrome suspension straps, tubular ladders, socket/USB boxes & ceiling LED coves |
| **`SL` Sleeper** | [`lhb_sl.glb`](src/railway/web/static/assets/models/lhb_sl.glb) | `80` | Non-AC open **4-bar stainless steel security windows** with top storm louvers, spinning wire-caged Imperial ceiling fans, padded daytime backrests & emergency alarm chain pull handles |
| **`CC` / `EC` Chair Car** | [`lhb_cc.glb`](src/railway/web/static/assets/models/lhb_cc.glb) | `78` / `56` | Vande Bharat / Shatabdi `3+2` / `2+2` ergonomic reclining seats, crisp white antimacassar headrest covers, seatback folded trays & enclosed overhead aircraft baggage bins |
| **`GS` Unreserved** | [`lhb_gs.glb`](src/railway/web/static/assets/models/lhb_gs.glb) | `108` (`2S`/`GS`) | **Zero sleeper bunks** — facing `3+2` steel-slate cushioned commuter benches, continuous tubular chrome overhead luggage racks, ceiling grab straps, 4-bar windows & locked walk-in seat selection |

---

## 🌐 6-Mode Transit & Vacation Suite

1. **🚆 Trains (`search-tab`):** Station autocomplete across `8,990+` stations, strict journey-date `running_days` filtering, direct + **1-Interchange** hub routing (showing exact board/deboard stations & layover duration), continuous 2D + 3D coach picker, Senior Citizen (`40%`), Divyangjan UDID (`50%`), Ladies, and Tatkal quotas, plus 3D Holographic ERS flip-tickets.
2. **🚌 Buses (`buses-tab`):** Intercity & hill-station operators featuring realistic **Upper & Lower Deck sleeper (`2+1`) and seater (`2+2`)** interactive coach seat maps with boarding/dropping points.
3. **✈️ Flights (`flights-tab`):** Search across **121 Indian airports** & **1,373 flight corridors** (direct + 1-stop hub connections via DEL/BOM/BLR/HYD/MAA/CCU) paired with an aircraft fuselage **Business (`2+2`) & Economy (`3+3`)** interactive cabin seat map.
4. **🚇 Metro (`metro-tab`):** Real **Dijkstra shortest-path graph solver** across **8 Indian Metro networks** (*Bengaluru Namma Metro Purple/Green/Yellow lines, Delhi DMRC, Chennai, Hyderabad, Mumbai, Kolkata, Kochi, Pune*) with line-change penalties, station paths, fares, and instant QR pass issuance.
5. **🚕 Cabs (`cabs-tab`):** Area-zoned urban dispatch across **10 active cities** (*Bengaluru, Delhi NCR, Mumbai, Chennai, Hyderabad, Kolkata, Pune, Goa, Mysuru, Jaipur*) rendered live on **OpenStreetMap + Leaflet + OSRM** road polylines with Auto, Mini, EV, Sedan, SUV categories and Uber dispatch estimates.
6. **🌴 Vacation Planner (`vacation-tab`):** Dedicated `A ➔ B` end-to-end trip builder combining synced inbound rail/flight/bus legs, real destination hotels & IRCTC retiring rooms, top tourist landmarks, day-by-day itineraries, and Backpacker / Comfort / Luxury budget calculators.
7. **🤖 AI Lab & Ask DISHA 2.0 (`AI Live`):** Concurrent Tatkal Rush simulation, real-time feed, FIFO Waiting List auto-promoter daemon, PNR refund-preview analyzer, and local NLP chatbot supporting train search, corridor/distance queries, PNR lookup, quotas, and direct mode navigation.

---

## 🗄️ All-India Multi-Modal SQLite Dataset

Unified inside [`data/railway.db`](data/railway.db) (`13 MB`, indexed for sub-50ms Java JDBC and Python `sqlite3` serverless lookups):

| Domain Table | Record Count | Purpose |
| :--- | :---: | :--- |
| `stations` | `8,990` | Station codes, names, cities, states, zones, coordinates & halt importance |
| `trains_catalog` | `5,186` | Real train metadata, 24h departures/arrivals, running-day bitmasks & LHB rakes |
| `train_stops` | `104,078` | Ordered stop-by-stop schedules, halt durations, cumulative km & day numbers |
| `airports` / `flight_routes` | `121` / `1,373` | Domestic aviation hubs, IATA codes, Economy/Business fares & durations |
| `bus_routes` | `120+` | Intercity RTC/Volvo schedules plus dynamic Haversine corridor synthesis |
| `metro_stations` / `metro_edges` | `359` / `712` | Multi-city metro graph topology across 8 metro systems |
| `hotels` | `699` | Destination hotels & station retiring rooms with pricing & amenities |
| `tourist_places` | `333` | Destination attractions, ratings, visiting hours & entry fees |
| `bookings` / `multimodal_bookings` | `10,000+` seeded | Historical reservations for realistic load testing, WL queues & PNR lookup |

---

## 🏗️ System Architecture

```mermaid
flowchart TD
    subgraph Client ["Browser Client (Clear-Glass Web UI)"]
        UI["IRCTC Portal (index.html + Two-Slide Search/Results)"]
        CoachUI["Coach Modal: 2D Floorplan + Three.js GLB Walk-Through"]
        StudioUI["Standalone 3D Studio (/coach-3d-preview.html)"]
        MapUI["Cab Sector Map (Leaflet + OpenStreetMap + OSRM)"]
        DishaUI["Ask DISHA 2.0 Hologram Orb + Web Audio Synth"]
    end

    subgraph VercelEdge ["Vercel Production Runtime"]
        CDN["Vercel Global CDN (Static HTML/CSS/JS + 6 .glb PBR Models)"]
        PyAPI["Python 3.12 Fluid Serverless API (api/index.py)"]
    end

    subgraph JavaRuntime ["Local Java 21 / Spring Boot 3.3 Runtime"]
        HttpSrv["Built-in HttpServer (:8080) & Spring Boot Controllers"]
        Catalog["NetworkCatalogService (8,990 Stations / Interchange Engine)"]
        MultiSvc["MultiModalService & VacationPlannerService (Dijkstra Metro)"]
        BookingSvc["BookingService (Synchronized Seat Allocator)"]
        Swarm["AiSwarmManager (Thread Pool) & WaitingListWorker Daemon"]
        DishaSvc["DishaChatbotService (Local NLP)"]
    end

    subgraph DataLayer ["Unified Persistence & 3D Asset Builders"]
        SQLite[("SQLite Catalog (data/railway.db • 13 MB)")]
        CSV[("CSV Backup (data/bookings.csv)")]
        GlbGen["3D Sculptors (build_lhb_coach_glb.py / blender_lhb_coach_studio.py)"]
    end

    UI -->|"Production /api/*"| PyAPI
    UI -->|"Localhost :8080 /api/*"| HttpSrv
    CoachUI -->|"GLTFLoader model/gltf-binary"| CDN
    StudioUI -->|"GLTFLoader + OrbitControls"| CDN
    MapUI -.->|"Road Polylines"| UI
    DishaUI -->|"POST /api/ai/disha"| PyAPI
    DishaUI -->|"POST /api/ai/disha"| HttpSrv

    PyAPI -->|"Read-Only Bundle + /tmp Writes"| SQLite
    HttpSrv --> Catalog
    HttpSrv --> MultiSvc
    HttpSrv --> BookingSvc
    HttpSrv --> Swarm
    HttpSrv --> DishaSvc
    Swarm -->|"Concurrent Rush"| BookingSvc
    BookingSvc -->|"ACID Transactions"| SQLite
    BookingSvc -->|"Audit Fallback"| CSV
    GlbGen -.->|"Compiles Binary .glb + Textures"| CDN
```

---

## 🧬 Object-Oriented Domain Design

```mermaid
classDiagram
    class Ticket {
        <<abstract>>
        #double baseFare
        #Passenger passenger
        #String quota
        +abstract double calculateFare()
        +double getUnitFare()
        +double getConcessionAmount()
    }

    class GeneralTicket {
        +double calculateFare()
    }

    class SleeperTicket {
        +double calculateFare()
    }

    class ACTicket {
        +double calculateFare()
    }

    class TatkalTicket {
        -double tatkalSurcharge
        +double calculateFare()
        +double getTatkalSurcharge()
    }

    class VandeBharatTicket {
        -boolean executiveClass
        +double getSurgeMultiplier()
        +double calculateFare()
    }

    class Passenger {
        -String name
        -int age
        +boolean isSeniorCitizen()
        +double getDiscountFactor()
        +String getCategory()
    }

    class SeniorPassenger {
        +double getDiscountFactor()
        +String getCategory()
    }

    class DivyangPassenger {
        -String disabilityCardNumber
        +double getDiscountFactor()
        +String getMaskedCardNumber()
    }

    class Train {
        -String number
        -String name
        -int availableSeats
        -int totalSeats
        +synchronized boolean reserveSeats(int count)
        +synchronized void releaseSeats(int count)
    }

    class Booking {
        -String pnr
        -Train train
        -Passenger passenger
        -Ticket ticket
        -BookingStatus status
        -int waitingListNumber
        +String getStatusLabel()
        +boolean isTatkal()
    }

    class CoachLayout {
        -String coachId
        -TicketClass ticketClass
        -List~CoachSeat~ seats
        +int countByBerthType(BerthType)
        +boolean isFullyBooked()
    }

    Ticket <|-- GeneralTicket
    Ticket <|-- SleeperTicket
    Ticket <|-- ACTicket
    Ticket <|-- TatkalTicket
    Ticket <|-- VandeBharatTicket
    Passenger <|-- SeniorPassenger
    Passenger <|-- DivyangPassenger
    Booking o-- Train
    Booking o-- Passenger
    Booking o-- Ticket
```

---

## 📁 Repository Structure

```text
irctc-clone/
├── api/
│   └── index.py                        # Zero-dependency Python 3.12 Vercel Serverless API (SQLite + /tmp writes)
├── data/
│   ├── railway.db                      # Unified 13 MB multi-modal catalog + seeded bookings
│   └── bookings.csv                    # CSV booking audit fallback
├── scripts/
│   ├── build_lhb_coach_glb.py          # Procedural glTF 2.0 (.glb) 3D interior compiler + PBR PNG textures
│   ├── blender_lhb_coach_studio.py     # Companion Blender (bpy) parametric builder
│   └── build_multimodal_db.py          # Open-source dataset normalization & SQLite schema builder
├── src/railway/
│   ├── ai/                             # AiSwarmManager, AiPassengerBot, AiEvent, DishaChatbotService
│   ├── app/                            # WebServer (:8080 HTTP + static + .glb MIME), RailwayWebApplication, CLI entry
│   ├── exception/                      # RailwayException, InvalidInputException, BookingNotFoundException, SeatUnavailableException
│   ├── model/                          # Train, TrainSchedule, StationStop, StationInfo, InterchangeRoute, CoachLayout, Ticket hierarchy, Passenger hierarchy, Quota, Booking
│   ├── repository/                     # BookingRepository, JdbcBookingRepository, FileBookingRepository
│   ├── service/                        # NetworkCatalogService, MultiModalService, VacationPlannerService, BookingService, FareCalculatorService, CancellationPolicy, DemoPaymentService, TrainService, WaitingListWorker
│   ├── test/                           # AutomatedTestRunner (201 checks), ExpandedSystemTestSuite, EdgeCaseUnitTestRunner
│   ├── ui/                             # ConsoleMenu
│   └── web/
│       ├── dto/                        # ApiResponse, BookingRequest
│       ├── handler/                    # MultiModalHttpHandlers
│       ├── spring/                     # BookingApiController, TrainApiController, WebViewController
│       ├── util/                       # JsonUtil, MultiModalJsonUtil
│       └── static/
│           ├── index.html              # Clear-glass Two-Slide portal UI
│           ├── coach-3d-preview.html   # Standalone 3D Coach Interior Studio
│           ├── assets/models/          # lhb_1a.glb, lhb_2a.glb, lhb_3a.glb, lhb_sl.glb, lhb_cc.glb, lhb_gs.glb
│           ├── css/                    # irctc-theme.css, style.css
│           └── js/                     # coach-3d.js, multimodal-app.js, irctc-app.js, disha-chat.js, app.js
├── vercel.json                         # Vercel outputDirectory, /api rewrite & model/gltf-binary headers
├── .vercelignore                       # Excludes raw datasets & build artifacts from serverless bundle
├── compile.sh / test.sh / run_web.sh   # Zero-dependency Java compilation, testing & server startup scripts
└── run_springboot.sh / run.sh          # Spring Boot 3.3 Gradle & interactive CLI runners
```

---

## 🚀 Quick Start & Deployment

### Option 1: Live Production Portal (Vercel)
* **Main Web Portal:** https://irctcclone.vercel.app
* **3D LHB Coach Model Studio:** https://irctcclone.vercel.app/coach-3d-preview.html?v=4

### Option 2: Run Locally with Java 21 (Zero Build Tool Setup Required)

```bash
git clone https://github.com/algoreetham/irctc-clone.git
cd irctc-clone

chmod +x compile.sh run_web.sh test.sh run.sh
./compile.sh
./run_web.sh
```

Open **`http://localhost:8080`** (or **`http://localhost:8080/coach-3d-preview.html?v=4`**).

### Option 3: Spring Boot 3.3 or Console CLI
```bash
./run_springboot.sh   # Gradle Spring Boot server on :8080
./run.sh              # Interactive terminal booking menu
```

### Rebuild the 3D `.glb` Interior Models (Optional)
```bash
python3 scripts/build_lhb_coach_glb.py
# Or inside Blender Desktop / CLI:
blender --background --python scripts/blender_lhb_coach_studio.py
```

---

## 🧪 Automated Verification Suite

The project ships with **201 end-to-end & integration checks** (`AutomatedTestRunner` + `ExpandedSystemTestSuite`) alongside **10 dedicated domain/repository/AI edge-case checks** (`EdgeCaseUnitTestRunner`):

```bash
./compile.sh
./test.sh
java -cp bin:lib/sqlite-jdbc.jar railway.test.EdgeCaseUnitTestRunner
```

```text
================================================================
   TEST SUMMARY: 201 PASSED, 0 FAILED (TOTAL 201)
================================================================

================================================================
   EDGE-CASE TEST SUMMARY: 10 PASSED, 0 FAILED (TOTAL 10)
================================================================
```

---

## 📡 REST API Documentation

Both the local Java server (`:8080`) and Vercel Python serverless runtime (`/api/index.py`) serve identical JSON envelopes (`{ "success": bool, "message": str, "data": ... }`):

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/stations/stats` | Returns total catalog stations (`8,990`), trains (`5,186`), and load state |
| `GET` | `/api/stations/search?q=...&limit=15` | Autocomplete across station codes, cities, states, and halt counts |
| `GET` | `/api/trains/network-search?source=...&destination=...&date=...&strictDay=true` | Direct routes + 1-interchange hub connections (`<= 18 km` transfers) |
| `GET` | `/api/trains/corridor?from=...&to=...` & `/api/trains/station?q=...` | Corridor-order & station-halt timetable queries |
| `GET` | `/api/trains/{num}/coaches` & `/coaches/{coachId}/seats?classCode=...` | Rake composition and class-accurate LHB berth layout (`1A`..`2S`) |
| `GET` | `/api/trains/{num}/coach-preview?ticketClass=...&coachId=...` | Lightweight LHB coach summary with per-berth-type availability counts |
| `GET` | `/api/trains/{num}/schedule` & `/live?progress=45` & `/segment?from=...&to=...` | Full timetable, simulated GPS live stop status with `coveredDistanceKm`/`remainingDistanceKm`, and intermediate slices |
| `GET` | `/api/trains/fare?trainNumber=...&ticketClass=...&quota=...&age=...&seats=...` | Transparent GST, surge, Vande Bharat & concession fare breakdown |
| `GET` | `/api/trains/{num}/fare-matrix?quota=...&age=...&seats=...` | All-class fare matrix across applicable `TicketClass` tiers |
| `GET` | `/api/flights` & `POST /api/flights/book` | Direct + 1-stop flight search & aircraft e-boarding pass booking |
| `GET` | `/api/buses` & `POST /api/buses/book` | Intercity RTC/Volvo buses & multi-deck booking ledger |
| `GET` | `/api/metro/cities` & `/stations` & `/route` & `POST /api/metro/book` | 8-city Dijkstra metro routing & QR pass issuance |
| `GET` | `/api/cab/estimate` & `POST /api/cab/book` | Distance/tariff estimation & doorstep ride booking |
| `GET` | `/api/vacation/plan` & `POST /api/vacation/book-room` | Synchronized transport, real hotels, tourist attractions, itinerary & budget |
| `GET` | `/api/multimodal/compare` & `/api/multimodal/bookings` | Unified cross-mode comparison (`Train` vs `Flight` vs `Bus` vs `Cab`) |
| `POST` | `/api/bookings` & `POST /api/bookings/{pnr}/cancel` | Atomic ticket reservation, Tatkal queuing, WL auto-promotion & cancel |
| `GET` | `/api/bookings` & `/stats` & `/{pnr}/refund-preview` | PNR lookup, status filtering, quota/revenue telemetry & refund calculator |
| `POST` | `/api/ai/disha` & `POST /api/ai/rush` & `GET /api/ai/feed` | Ask DISHA 2.0 NLP engine & concurrent Tatkal Rush swarm controls |

---

## 🎓 Academic Course Outcomes (`E1CSA25306`)

| Course Outcome | Academic Rubric | Implementation in Codebase |
| :--- | :--- | :--- |
| **CO-1** | Classes, Encapsulation & Defensive Validation | Encapsulated domain entities with strict constructor/setter guards (`Train.java`, `Passenger.java`, `StationInfo.java`). |
| **CO-2** | Inheritance, Abstraction & Polymorphism | `SeniorPassenger` & `DivyangPassenger` extending `Passenger`; dynamic `Ticket` hierarchy (`GeneralTicket`, `SleeperTicket`, `ACTicket`, `TatkalTicket`, `VandeBharatTicket`). |
| **CO-3** | Multithreading & Synchronization | `AiSwarmManager` thread pool, `synchronized` `reserveSeats()` / `releaseSeats()`, and `WaitingListWorker` daemon (`wait()` / `notifyAll()`). |
| **CO-4** | Collections, Queues, Graphs & Streams | FIFO `Queue<Booking>` waiting list, `Hashtable` $O(1)$ train index, Dijkstra priority-queue Metro solver, Stream API filtering/sorting. |
| **CO-5** | JDBC SQLite Persistence & Full-Stack Web/Cloud | `JdbcBookingRepository` prepared transactions, dual static/serverless Vercel deployment (`api/index.py` + `vercel.json`), and Spring Boot 3.3 REST APIs. |

---

## 👤 Author & License

* **Author:** Preetham Singh ([@algoreetham](https://github.com/algoreetham))
* **Institution:** Alliance School of Advanced Computing, Alliance University (`B.Tech CSE — E1CSA25306`)
* **License:** Open-source under the [MIT License](LICENSE).
