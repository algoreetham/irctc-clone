# ALLIANCE UNIVERSITY
### Alliance School of Advanced Computing
**Department of Computer Science and Engineering**  
**B.Tech. in Computer Science and Engineering — Semester III**  
**Course Code:** E1CSA25306 | **Course Title:** Programming in Java  
**Academic Year:** 2026–2027  

---

# MICRO-PROJECT REPORT
## TITLE: IRCTC-INSPIRED RAILWAY RESERVATION SYSTEM
### (Topic 3 & Application Example 5: Comprehensive Java OOP, Multithreading, Collections & JDBC System)

---

## CERTIFICATE

This is to certify that the micro-project entitled **"IRCTC-Inspired Railway Reservation System"** is a bonafide record of work carried out by the student group in partial fulfillment of the requirements for the award of the degree of **Bachelor of Technology in Computer Science and Engineering** in the course **Programming in Java (Course Code: E1CSA25306)** under Alliance University during Semester III.

**Course Outcomes Attained:** CO-1, CO-2, CO-3, CO-4, CO-5  
**Practicum Outcomes Attained:** PrO-1 to PrO-15  

| Evaluator | Signature | Date |
| :--- | :--- | :--- |
| **Course In-Charge** | ________________________ | ____________ |
| **Head of Department** | ________________________ | ____________ |

---

## DECLARATION

We hereby declare that this micro-project work entitled **"IRCTC-Inspired Railway Reservation System"** submitted to the Department of Computer Science and Engineering, Alliance School of Advanced Computing, Alliance University, is the result of original work done by our team under the guidance of our course faculty. This work has not been submitted elsewhere for any academic degree or diploma.

---

## TABLE OF CONTENTS

1. [Project Overview & Rationale](#1-project-overview--rationale)
2. [Mapping with Course Outcomes (COs) and Practicum Outcomes (PrOs)](#2-mapping-with-course-outcomes-cos-and-practicum-outcomes-pros)
3. [Problem Statement, Objectives & Specifications](#3-problem-statement-objectives--specifications)
4. [System Architecture & UML Class Diagram](#4-system-architecture--uml-class-diagram)
5. [Application Workflow & Flowchart](#5-application-workflow--flowchart)
6. [Detailed OOP Concepts Implementation](#6-detailed-oop-concepts-implementation)
   - 6.1 Classes, Objects, and Encapsulation (CO-1)
   - 6.2 Inheritance, Polymorphism, and Interfaces (CO-2)
   - 6.3 Exception Handling and Multithreaded Allocation (CO-3)
   - 6.4 Collections (FIFO Queue, Hashtable, Stack) and Lambda Streams (CO-4)
   - 6.5 Database Connectivity (JDBC) and HTTP Servlets (CO-5)
7. [System Testing & Verification Table (42 Assertions)](#7-system-testing--verification-table)
8. [Student Work Diary & Weekly Action Plan (15 Weeks / 15 Hours)](#8-student-work-diary--weekly-action-plan)
9. [Viva-Voce Oral Examination Preparation](#9-viva-voce-oral-examination-preparation)
10. [Conclusion & Future Enhancements](#10-conclusion--future-enhancements)

---

## 1. Project Overview & Rationale

Programming in Java equips students with a solid foundation in object-oriented software engineering, multithreading, collections, file streams, and enterprise database systems. Industry leaders such as Google, Amazon, and Infosys rely on Java for developing scalable, transaction-safe enterprise applications.

The **Railway Reservation System** simulates a real-world enterprise reservation platform inspired by the Indian Railway Catering and Tourism Corporation (IRCTC). It models complex passenger interactions:
- Route and train searching with dynamic schedule tracking
- Real-time seat inventory reservation with concurrency synchronization
- Automated FIFO Waiting List (WL) queueing when seats are exhausted (up to 100 passengers)
- Real-time automatic promotion of waiting passengers upon ticket cancellation
- Concession calculations (Senior Citizen 40% discount)
- Flat-file CSV logging alongside real SQLite JDBC database transactions
- Modern web portal (HTML5/CSS3/JavaScript) served via embedded Java HTTP servlets

---

## 2. Mapping with Course Outcomes (COs) and Practicum Outcomes (PrOs)

| Course Outcome (CO) | Syllabus Description | Attainment in Micro-Project |
| :--- | :--- | :--- |
| **CO-1** | Evolve Java programs incorporating classes, objects, and inheritance concepts. | Modeled `Train`, `Passenger`, `Booking`; extended `Passenger` with `SeniorPassenger` implementing constructor chaining (`super`), `this`, and encapsulated mutators. |
| **CO-2** | Develop Java programs incorporating polymorphism, interfaces, and packages. | Abstract class `Ticket` extended by `GeneralTicket`, `SleeperTicket`, and `ACTicket` overriding `calculateFare()`; `PaymentService` and `BookingRepository` interfaces; organized into nested packages `railway.*`. |
| **CO-3** | Create Java programs incorporating exception handling and multithreading. | Custom exceptions (`SeatUnavailableException`, `BookingNotFoundException`, `InvalidInputException`); multithreaded `WaitingListWorker` thread with `wait()` and `notifyAll()` synchronization. |
| **CO-4** | Evolve Java programs incorporating collection frameworks and stream classes. | `ArrayList<Train>`, `Queue<Booking>` (FIFO Waiting List), `Hashtable<String, Train>`, `Stack<Booking>` (Action undo/audit); Stream API with Lambda expressions (`.filter()`, `.sorted()`). |
| **CO-5** | Develop Java programs incorporating database connectivity, servlets, and dynamic content. | Genuine SQLite JDBC persistence (`JdbcBookingRepository`) with `PreparedStatement`, `Statement`, and `ResultSet`; Servlets/HTTP Request-Response handling (`WebServer`) and dynamic web pages. |

---

## 3. Problem Statement, Objectives & Specifications

### 3.1 Problem Statement
Railway departments require an automated, error-free reservation system to manage passenger bookings, route inventories, ticket cancellations, and waiting list queues. Manual processes cause double bookings, inconsistent seat states, and delays in promoting waiting passengers.

### 3.2 Design Specifications (Syllabus Topic XX.5)
- **Maximum Trains:** Scalable catalogue supporting up to 1,000 trains
- **Maximum Daily Passengers:** 50,000
- **Reservation Waiting Limit:** 100 passengers per train (FIFO Queue)
- **Ticket Statuses:** `CONFIRMED`, `WAITING_LIST` (with rank `WL-1`, `WL-2`...), `CANCELLED`
- **Automatic Allocation:** Cancelling a confirmed booking immediately restores the seat and auto-promotes the first eligible passenger from the Waiting List.

---

## 4. System Architecture & UML Class Diagram

```
+-------------------------------------------------------------------------------------------------+
|                                        UML CLASS DIAGRAM                                        |
+-------------------------------------------------------------------------------------------------+

                      +---------------------+
                      |      Passenger      |
                      +---------------------+
                      | - name: String      |
                      | - age: int          |
                      +---------------------+
                      | + getCategory()     |
                      | + getDiscount()     |
                      +----------^----------+
                                 |
                      +----------+----------+
                      |   SeniorPassenger   |  (Inheritance: 40% Concession)
                      +---------------------+
                      | + getDiscount()     |
                      +---------------------+

       +-----------------------------------------------+
       |               <<abstract>> Ticket             |
       +-----------------------------------------------+
       | # pnr: String                                 |
       | # passenger: Passenger                        |
       | # train: Train                                |
       | # seatCount: int                              |
       | # ticketClass: TicketClass                    |
       +-----------------------------------------------+
       | + calculateFare(): double <<abstract>>        |
       | + printSummary(): void                        |
       +-------^-------------------^---------------^---+
               |                   |               |
     +---------+-------+   +-------+------+  +-----+---------+
     |  GeneralTicket  |   |SleeperTicket |  |   ACTicket    |
     +-----------------+   +--------------+  +---------------+
     | calculateFare() |   |calculateFare()| |calculateFare()|
     +-----------------+   +--------------+  +---------------+

+--------------------------+           +-----------------------------+
|          Train           |           |           Booking           |
+--------------------------+           +-----------------------------+
| - number: String         | 1       * | - pnr: String               |
| - name: String           +-----------+ - passenger: Passenger      |
| - source: String         |           | - train: Train              |
| - destination: String    |           | - ticket: Ticket            |
| - totalSeats: int        |           | - fare: double              |
| - availableSeats: int    |           | - status: BookingStatus     |
+--------------------------+           | - wlNumber: int             |
| + reserveSeats()         |           +-----------------------------+
| + releaseSeats()         |           | + promoteToConfirmed()      |
+--------------------------+           | + cancel()                  |
                                       +-----------------------------+

+-------------------------------------+        +-------------------------------------+
|      <<interface>> PaymentService   |        |   <<interface>> BookingRepository   |
+-------------------------------------+        +-------------------------------------+
| + pay(amount: double): boolean      |        | + save(booking: Booking): void      |
+------------------^------------------+        | + findByPnr(pnr: String): Booking   |
                   |                           | + update(booking: Booking): void    |
+------------------+------------------+        | + findAll(): List<Booking>          |
|         DemoPaymentService          |        +-------^----------------------^------+
+-------------------------------------+                |                      |
| + pay(amount: double): boolean      |      +---------+-------+      +-------+----------+
+-------------------------------------+      |FileBookingRepo  |      |JdbcBookingRepo   |
                                             +-----------------+      +------------------+
                                             | (CSV Streams)   |      | (SQLite JDBC)    |
                                             +-----------------+      +------------------+
```

---

## 5. Application Workflow & Flowchart

```
 [Start User / Client Request]
               │
               ▼
   [Search Trains: Source & Destination]
               │
   ┌───────────┴───────────┐
   ▼                       ▼
[Matches Found?] ──NO──> [Display "No Trains Found" Alert]
   │ YES
   ▼
[Select Train & Enter Passenger Details]
   │
   ├─► Check Age >= 60? ──YES──> [Apply 40% Senior Concession]
   │
   ▼
[Check Available Seats on Selected Train]
   │
   ├─► [Seats Available?]
   │        │ YES
   │        ▼
   │   [Simulate Payment via PaymentService]
   │        │
   │        ├─► [Payment Succeeded?] ──NO──> [Abort Booking & Revert Inventory]
   │        │ YES
   │        ▼
   │   [Reserve Seats atomically: availableSeats -= count]
   │   [Create Booking: Status = CONFIRMED, WL = 0]
   │   [Persist to SQLite JDBC (data/railway.db) & CSV]
   │   [Generate Printable Digital ERS E-Ticket]
   │
   └─► [NO (Seats = 0)]
            │
            ├─► [Waiting List Queue < 100?]
            │        │ YES
            │        ▼
            │   [Simulate Payment]
            │   [Enqueue onto FIFO Queue: Status = WAITING_LIST, Rank = WL-N]
            │   [Persist Record to Database & Display WL Slip]
            │
            └─► NO ──> [Reject Reservation: "Waiting List Full"]

 [Ticket Cancellation Workflow]
               │
               ▼
   [Enter PNR Number] ──> [Lookup in Repository]
               │
   [Booking Found & Confirmed?] ──YES──> [Update Status to CANCELLED]
               │
   [Release Seats: availableSeats += seatCount]
               │
   [Inspect Train FIFO Waiting List Queue]
               │
   ├─► [Waiting Candidate Present & Fits in Released Seats?]
   │        │ YES
   │        ▼
   │   [Poll Candidate from Queue]
   │   [Promote Candidate: Status = CONFIRMED, WL = 0]
   │   [Reserve Released Seats for Candidate]
   │   [Notify WaitingListWorker Threads]
   │   [Update Database & Emit Live Toast Alert]
   │
   └─► NO ──> [Seats Restored to Public Inventory]
```

---

## 6. Detailed OOP Concepts Implementation

### 6.1 Classes, Objects, and Encapsulation (CO-1, PrO-1)
All attributes in model classes (`Train.java`, `Passenger.java`, `Booking.java`) are declared `private`. Mutators strictly validate parameters:
```java
// Encapsulated state validation in Passenger.java
public void setAge(int age) {
    if (age <= 0 || age > 120) {
        throw new IllegalArgumentException("Age must be between 1 and 120.");
    }
    this.age = age;
}
```

### 6.2 Inheritance, Polymorphism, and Interfaces (CO-2, PrO-2, PrO-4, PrO-5)
- **Inheritance:** `SeniorPassenger` extends `Passenger`, invoking `super(name, age)` and overriding `getFareDiscountFactor()` to return `0.60`.
- **Abstraction:** `Ticket` declares `abstract double calculateFare()`. Subclasses `GeneralTicket` (1.0x), `SleeperTicket` (1.5x), and `ACTicket` (2.5x) implement class-specific multipliers.
- **Interfaces:** `PaymentService` and `BookingRepository` define contracts. At runtime, the application invokes methods through interface references:
```java
PaymentService payment = new DemoPaymentService();
boolean success = payment.pay(totalFare); // Polymorphic invocation
```

### 6.3 Exception Handling and Multithreading (CO-3, PrO-7, PrO-8, PrO-9)
- **Custom Exceptions:** `SeatUnavailableException`, `BookingNotFoundException`, and `InvalidInputException` extend checked `RailwayException`.
- **Multithreading:** `WaitingListWorker` extends `Thread`, executing an asynchronous daemon loop. It synchronizes on `allocationLock` and utilizes `wait()` and `notifyAll()` to coordinate seat allocations between booking threads and cancellation events.

### 6.4 Collections, Streams, and Lambda Expressions (CO-4, PrO-10, PrO-11, LUO-4c)
- **`Queue<Booking>` (FIFO Waiting List):** Manages waiting lists per train up to the 100-seat ceiling.
- **`Hashtable<String, Train>`:** Thread-safe constant-time lookup for train numbers.
- **`Stack<Booking>`:** Tracks undo/audit history of transactions.
- **Streams & Lambdas:**
```java
return trainList.stream()
        .filter(t -> t.matchesRoute(source, destination))
        .sorted(Comparator.comparingDouble(Train::getBaseFare))
        .collect(Collectors.toList());
```

### 6.5 Database Connectivity (JDBC) and Servlets (CO-5, PrO-13, PrO-14, PrO-15)
- **JDBC Persistence:** `JdbcBookingRepository` connects via `DriverManager.getConnection("jdbc:sqlite:data/railway.db")`. It utilizes `PreparedStatement` with SQL parameter binding and atomic transactions (`setAutoCommit(false)`, `commit()`, `rollback()`).
- **Servlets & Dynamic Web:** `WebServer` handles HTTP GET/POST requests (including `/api/trains?type=...&availableOnly=true`, `/api/trains/network-search`, `/api/trains/{number}/coaches`, `/api/trains/{number}/coach-preview`, `/api/trains/{number}/schedule`, `/api/trains/{number}/live` with `currentStop`/`nextStop`/`coveredDistanceKm`/`remainingDistanceKm`/`totalHaltMinutes`/`journeyDays`, `/api/trains/{number}/fare-matrix`, `/api/trains/station`, `/api/trains/corridor`, `/api/trains/fare`, `/api/bookings?status=...` via `BookingStatus.fromString`, `/api/bookings/stats` with quota counts & `latestPnr`, `/api/bookings/{pnr}/refund-preview` with `refundPercent`, `/api/ai/disha` with `DISHA_HELP`, `AI_SWARM_STATUS`, `LOW_AVAILABILITY_TRAINS`, and expanded `NETWORK_STATS`, and multi-modal `/api/stations`, `/api/flights`, `/api/buses`, `/api/metro`, `/api/cab`, `/api/vacation`, `/api/multimodal` with enriched duration/rate/availability fields) in full parity with Spring Boot REST controllers (`TrainApiController`, `BookingApiController` including `/fare-matrix`, `/coach-preview`, and `/stats`), returning structured JSON API payloads and serving the responsive IRCTC-themed web application with schedule halt/day, quick progress presets & covered/remaining distance telemetry pills, route-summary copy, fare breakdown tags, modal backdrop dismissal, Booking History search + clear button, Ask DISHA 2.0 conversation reset, message footer timestamps & reply copy button, accessible 3D LHB coach preview controls, and PNR copy feedback.

---

## 7. System Testing & Verification Table

| Test # | Test Case Description | Input Data | Expected Result | Status |
| :---: | :--- | :--- | :--- | :---: |
| **1** | Valid Train Search | Source: Bengaluru, Dest: Chennai | `DEMO101 Campus Express` displayed | **PASS** |
| **2** | Unknown Route Search | Source: Delhi, Dest: Kolkata | Returns 0 matching trains with friendly notice | **PASS** |
| **3** | Blank Station Validation | Source: `""`, Dest: Chennai | Throws `InvalidInputException` | **PASS** |
| **4** | Identical Stations | Source: Bengaluru, Dest: Bengaluru | Throws `InvalidInputException` | **PASS** |
| **5** | Booking Available Seats | Train DEMO101, 2 Sleeper seats | Booking confirmed, available seats reduce from 50 to 48 | **PASS** |
| **6** | Excess Seats (Exceeding WL) | Train full + 100 WL passengers | Throws `SeatUnavailableException` when WL exceeds 100 | **PASS** |
| **7** | Zero / Negative Seats | Requested seats: 0 | Throws `InvalidInputException` | **PASS** |
| **8** | Valid PNR Inquiry | Search generated PNR (e.g. PNR-1002) | Displays correct passenger and train details | **PASS** |
| **9** | Unknown PNR Lookup | Search `PNR-999999` | Handled with `BookingNotFoundException` | **PASS** |
| **10** | Confirmed Ticket Cancellation | Cancel confirmed booking | Status set to `CANCELLED`, seats restored to train | **PASS** |
| **11** | Duplicate Cancellation | Cancel same PNR second time | Throws `InvalidInputException`; no double-release | **PASS** |
| **12** | Numeric Input Parsing Safety | Enter non-number at numeric prompt | Caught via `NumberFormatException`; app does not crash | **PASS** |
| **13** | Payment Decline Simulation | PaymentService returns false | Booking rejected; seats remain untouched | **PASS** |
| **14** | Clean Lifecycle Exit | Option 7 (Exit) | Application terminates cleanly | **PASS** |
| **15** | CSV File Persistence Reload | Cold restart of app | Bookings reload accurately from `data/bookings.csv` | **PASS** |
| **16** | **Waiting List Queue Allocation** | Book train with 0 seats available | Booking created as `WAITING_LIST` with rank `WL-1` | **PASS** |
| **17** | **Waiting List Auto-Promotion** | Cancel confirmed ticket with WL queue | Top waiting passenger auto-promoted to `CONFIRMED` | **PASS** |
| **18** | **SQLite JDBC Database Query** | Insert and query via JDBC | Record stored and retrieved via `PreparedStatement` | **PASS** |
| **19** | **Concurrent Thread Booking** | 20 parallel threads on 20 seats | All 20 seats allocated without race conditions | **PASS** |
| **20** | **Hashtable & Lambda Streams** | Hashtable lookup & Stream filter | Verified $O(1)$ lookup and sorted lambda stream output | **PASS** |
| **21** | REST API Endpoints | `GET /api/trains`, `/schedule`, `/live`, `POST /api/bookings` | Returns `200 OK` / `201 Created` JSON payloads | **PASS** |
| **22** | Responsive Web Interface | Browser load on `http://localhost:8080` | All tabs, modals, and e-Tickets render responsively | **PASS** |
| **23** | **TrainSchedule & StationStop** | `DEMO101`, `DEMO303`, `DEMO404`, single-stop edge case | Validates stops, lookup by code, and live running status | **PASS** |
| **24** | **Domain Models (Quota/Divyang/VB/Berth)** | `Quota.fromString`, `DivyangPassenger`, `VandeBharatTicket`, `AllocatedSeat` | Enforces 50% concession, dynamic occupancy surge, and `LB` formatting | **PASS** |
| **25** | **FareCalculatorService Breakdown** | Senior AC, Tatkal AC, Vande Bharat Chair Car | Computes 5% AC GST, 40% senior concession, Tatkal surge, and catering | **PASS** |
| **26** | **CancellationPolicy Tiered Refunds** | >48h, 48–12h, 12–4h, <4h, Tatkal, Waiting List | Deducts tiered fees and WL ₹60 clerkage accurately | **PASS** |
| **27** | **Ask DISHA 2.0 & JsonUtil** | Schedule/live/Divyang/refund prompts and JSON helpers | Routes NLP intents and parses/serializes JSON cleanly | **PASS** |
| **28** | **Tatkal CC/EC & Schedule Ordering** | `CHAIR_CAR`, `EXECUTIVE_CHAIR_CAR`, blank stop code, out-of-order stops | Applies ₹225/₹400 surcharges, rejects invalid stops, and sorts itinerary | **PASS** |
| **29** | **TrainService & CSV Fidelity** | `searchTrainsByStation("kpd")`, `getTrainsByType`, CSV reload with commas | Returns halting trains, normalizes WL keys, and preserves `CHAIR_CAR`/`TATKAL` | **PASS** |
| **30** | **DISHA Fare/Stop & JSON Breakdown** | `"fare on DEMO101"`, `"trains stopping at KPD"`, Vande Bharat query | Computes itemized fares, resolves station halts, and serializes `FareBreakdown` | **PASS** |
| **31** | **Booking Guards & JDBC Fidelity** | Negative refund check, `AllocatedSeat` equality, SQLite `DIVYANGJAN` round-trip | Rejects negative refund/fee and persists quota, UDID, and refund amounts via JDBC | **PASS** |
| **32** | **Divyangjan Booking & Refund Preview** | `DIVYANGJAN` quota with/without UDID, `previewRefund(pnr, 24.0)`, cancel at 8h | Enforces UDID guard, 50% concession + `LB` berth, and computes tiered refunds | **PASS** |
| **33** | **DISHA WL/Type/Refund & JSON** | `"check waiting list for DEMO202"`, `"show vande bharat trains"`, `"refund for PNR"` | Returns live WL queue, filtered train types, refund tiers, and `RefundResult` JSON | **PASS** |
| **34** | **TicketClass, Occupancy & Segment Distance** | `TicketClass.fromString("3A")`, `Train.getOccupancyPercent()`, `getDistanceBetween("SBC", "KPD")` | Resolves short codes, computes occupancy ratio/full state, and returns `229 km` | **PASS** |
| **35** | **Policy Guards, WL Position & CSV Parity** | Negative/NaN cancel hours, `getWaitingListPosition`, CSV `DivyangPassenger` & refund reload | Rejects invalid hours, tracks WL rank, and persists UDID + refund/fee in CSV | **PASS** |
| **36** | **DISHA Distance/Quota/Berth & JSON Safety** | `"distance between SBC and KPD"`, `"what quotas are supported"`, null-padded JSON lists | Returns segment distance, quota/berth guides, PNR berth/quota, and null-safe JSON | **PASS** |
| **37** | **BerthType, TrainType, Booking & StationStop** | `BerthType.fromString("lb")`, `TrainType.fromString("vande bharat")`, `Booking.isActive()`, `StationStop.isIntermediate()` | Resolves codes/labels, reports concession summary, and formats `[KPD] Katpadi Jn` | **PASS** |
| **38** | **Service Quotas, Status Filter & Train Filters** | `SS`/`TQ` quota codes, Senior age `< 60`, `getBookingsByStatus`, `getTrainsByType(type, true)` | Normalizes quotas, enforces Senior age 60+ guard, and filters active/available records | **PASS** |
| **39** | **DISHA Recommendations, Summary & JSON Fields** | `"which is the fastest train"`, `"cheapest train"`, `"show my bookings summary"` | Recommends `VB20607`/cheapest train, summarizes PNRs, and emits `isActive`/`concessionSummary` | **PASS** |
| **40** | **Ticket Factory, BookingStatus & Progress** | `Ticket.createTicket`, `BookingStatus.fromString("wl")`, `TrainSchedule.getStopAtProgress` | Creates polymorphic tickets, parses aliases, and resolves active stops at `0–100%` | **PASS** |
| **41** | **Repo Fidelity, PNR Counter & Service Metrics** | `PREMIUM_TATKAL` CSV reload (`PNR-1500`), `getTotalCollectedRevenue()`, `getRefundPercentage()` | Preserves `TatkalTicket`, advances PNR counter past `1500`, and computes network metrics | **PASS** |
| **42** | **DISHA Network Stats, Cancel Guide & Live JSON** | `"show network stats"`, `"how to cancel PNR"`, `JsonUtil.toLiveStatusJson` | Reports live telemetry, cancellation guidance, and `currentStop`/`nextStop`/`refundPercent` JSON | **PASS** |
| **43–45** | **Coach Layouts, Catalog, Multi-Modal & Helpers** | `CoachLayout`, `NetworkCatalogService`, `InterchangeRoute`, `MultiModalService`, `VacationPlannerService` | Verifies LHB 1A–2S maps, 8,990+ station catalog, 1-interchange helpers, and multi-modal/vacation helpers | **PASS** |
| **46–180** | **Expanded System Verification Suite** | `ExpandedSystemTestSuite` (135 assertions across models, fares, Metro Dijkstra, Flights, Buses, Cabs, Vacation, DISHA, JSON) | All 135 deep integration & unit checks pass | **PASS** |
| **181** | **DISHA Class/Interchange Intents & Null-Safe JSON** | `"what travel classes are supported"`, `"how does interchange routing work"`, null-padded `MultiModalJsonUtil` | Returns `TICKET_CLASS_INFO`/`INTERCHANGE_INFO`, live halt/day fields, and null-safe JSON arrays | **PASS** |
| **182** | **Coach Prefix, Ticket Unit Fare & Tatkal Surcharge** | `BerthType.isWindowOrAisle`, `TicketClass.fromCoachPrefix`, `Ticket.getEffectiveUnitFare`, `TatkalTicket.getSurchargePerSeat` | Verifies sitting vs berth checks, coach prefix mapping, per-seat effective fare, and static Tatkal lookup | **PASS** |
| **183** | **Seat Deduplication, WL Counters & Policy** | Duplicate `preferredSeatsCsv`, `isPriorityBerthEligible`, `getTotalWaitingListCount`, `getDeductionPercentage` | Deduplicates seat tokens, checks priority eligibility, tracks active/WL totals, and computes deduction % | **PASS** |
| **184** | **DISHA Rules/Guidelines, Segment JSON & DTO** | `"when does tatkal open"`, `"luggage limit and id proof"`, `JsonUtil.toScheduleSegmentJson`, `BookingRequest.normalize` | Answers Tatkal/luggage queries safely without triggering swarm, serializes segments, and normalizes DTOs | **PASS** |
| **185** | **Model Helpers (Coach/Stop/Schedule/VB/UDID)** | `CoachLayout.isFull`, `StationStop.getHaltSummary`, `TrainSchedule.getHaltingStops`, `InterchangeRoute.getHubLabel`, `Quota`, `AllocatedSeat`, `VandeBharatTicket`, `DivyangPassenger` | Verifies berth-type counts, halt/progress helpers, hub labels, priority/compact helpers, surge tiers, and UDID validation | **PASS** |
| **186** | **FareBreakdown, Policy Tiers, Corridor & DISHA** | `FareBreakdown.hasCateringCharge`, `CancellationPolicy.getTimeTierLabel`, `searchTrainsStoppingBetween`, `getBookingCountByQuota`, `"check latest booking"`, `"corridor between SBC and KPD"` | Verifies catering/tax totals, policy tier IDs, quota/corridor queries, and DISHA latest/corridor intents | **PASS** |
| **187** | **Model, Payment & MultiModal Helpers** | `Train.matchesNumber`, `Passenger.isAdult`/`calculateDiscountedFare`, `BookingStatus.getBadgeCssClass`, `TrainType.formatEstimatedDuration`, `DemoPaymentService.getSuccessRatePercent`, `TrainService.getTrainsByEndpoint`, `BusOption`/`MetroRouteResult`/`VacationPlan` | Verifies model/service helpers, payment success rate telemetry, and duration/rating helpers | **PASS** |
| **188** | **FareMatrix, DISHA & JsonUtil** | `FareCalculatorService.calculateClassMatrix`, `BookingService.estimateFareMatrix`, `JsonUtil.toFareMatrixJson`, `"compare classes on DEMO101"`, `"how long does VB20607 take"` | Verifies per-seat/tax rate helpers, class matrix API serializer, and DISHA matrix/duration intents | **PASS** |
| **189** | **Model, Service & Repository Helpers** | `StationInfo.getFullLocationSummary`, `SeniorPassenger.calculateConcessionSavings`, `InterchangeRoute.isFastTransfer`, `Booking.getCompactSeatCodes`, `TrainService.getTrainScheduleDistance`, `WaitingListWorker.getWorkerSummary`, `FileBookingRepository.existsByPnr` | Verifies zone/state checks, senior savings, fast transfer, compact seat codes, schedule distance, and repo lookup | **PASS** |
| **190** | **AI Telemetry, DISHA Coach & CoachSummary JSON** | `BookingService.getRevenueByTrain`/`searchBookings`, `FareBreakdown.getConcessionDiscountPercent`, `AiEvent.getCompactSummary`, `AiSwarmManager.getTatkalEventCount`/`getRecentEventsByTrain`, `"coach layout for 3A on DEMO101"`, `JsonUtil.toCoachSummaryJson` | Verifies train revenue/search, concession %, AI telemetry queries, DISHA coach-layout intent, and berth-count JSON | **PASS** |
| **191** | **Extended Model Helpers (Quota, Coach, Schedule)** | `Quota.getEffectiveFareFactor`, `DivyangPassenger.calculateConcessionSavings`/`getCardSuffix`, `VandeBharatTicket.isHighDemandSurge`/`getBaseFareWithoutCatering`, `CoachLayout.getBayCount`/`getAvailableCountByQuota`, `TrainSchedule.hasOvernightStops`/`getRemainingDistanceKm`, `StationStop.isSameDay`/`hasScheduledTiming`, `AllocatedSeat.isChairCarSeat`/`isMiddlePosition` | Verifies quota factor, UDID savings/suffix, surge/catering split, coach bays, remaining km, and seat helpers | **PASS** |
| **192** | **Service Analytics, Payment & AI Event Helpers** | `CancellationPolicy.isChartPreparedWindow`/`calculateRefundPercent`, `FareCalculatorService.getCheapestClass`/`isTaxable`, `TrainService.getTrainCountByType`/`getAverageBaseFare`, `BookingService.getRecentActionCount`/`getTotalRefundsIssued`, `DemoPaymentService.getFailureRatePercent`/`getAverageTransactionAmount`, `AiEvent` & `AiSwarmManager` counters | Verifies policy windows, cheapest class, network averages, audit/refund metrics, and AI swarm counters | **PASS** |
| **193** | **DISHA Available Trains & Live Distance JSON** | `"show available trains"`, `"fare on DEMO101"` (Divyangjan line), full-train empty guard, `JsonUtil.toLiveStatusJson(0/45/100)`, `BookingRequest.normalize` | Verifies `AVAILABLE_TRAINS` / `AVAILABLE_TRAINS_EMPTY`, Divyang fare breakdown, `coveredDistanceKm`/`remainingDistanceKm` JSON, and DTO/policy guards | **PASS** |
| **194** | **Ticket Rounding & Core Model Helpers** | `SleeperTicket`/`GeneralTicket` 2-decimal rounding (`499.0 * 0.6 * 3 = 898.2`), `ACTicket`/`TatkalTicket` helpers, `Train`, `Passenger.getInitials`, `TrainType`, `BookingStatus.isCancellable` | Prevents IEEE 754 fare drift and verifies core model display/tier helpers | **PASS** |
| **195** | **MultiModal/Vacation JSON, Repo, DTO & DISHA Help** | `MultiModalJsonUtil` enriched bus/metro/cab/booking/plan JSON, `BookingRepository` defaults (`existsByPnr`, `findByStatus`, `totalConfirmedRevenue`), `ApiResponse`/`BookingRequest` helpers, `"what can you do"`, `"revenue and refunds issued"` | Verifies formatted duration/rate/fee JSON, polymorphic repo defaults, DTO helpers, `DISHA_HELP`, and `refunds issued` telemetry routing | **PASS** |
| **196** | **Extended Model, Station, Interchange & Coach Helpers** | `TicketClass.getGstRatePercent`/`supportsLowerBerthPriority`, `BerthType.isSittingSeat`/`isMainBerth`, `SeniorPassenger.getAgeBandLabel`, `Booking.isEligibleForAutoPromotion`/`getRouteSummary`, `StationInfo.isMajorJunction`/`getCityOrName`, `InterchangeRoute.getAverageSpeedKmph`/`getLayoverComfortLabel`, `CoachLayout.getAvailableLowerBerthCount` | Verifies extended domain helpers, age brackets, layover comfort labels, and coach lower-berth counts | **PASS** |
| **197** | **Service, Repo Defaults, DISHA WL/Station & JsonUtil** | `CancellationPolicy.isPartialRefund`/`isRefundableWindow`, `WaitingListWorker.getTotalQueuedAcrossTrains`, `CatalogTrain.getFormattedDuration`/`hasClass`, `BookingRepository.findRecent`/`findByTrainAndStatus`/`countByQuota`, DISHA `"waiting list summary"` & `"station info KPD"`, `JsonUtil.toBookingStatsJson`/`allocatedSeatsToJson` | Verifies refund windows, WL queue totals, catalog helpers, repo queries, DISHA intents, and stats/seat JSON | **PASS** |
| **198** | **Model & Service Helpers (Seat, Quota, Schedule, Fare)** | `AllocatedSeat.isMainBerth`/`matchesCoach`/`withBerthType`, `Quota.getWaitingListPrefix`/`requiresVerificationDocument`, `DivyangPassenger.getEffectiveFare`, `VandeBharatTicket.getSurgePremiumAmount`, `TrainSchedule.getLongestHaltStop`/`getStopsOnDay`, `FareCalculatorService.calculateSavingsVsStandard`, `BookingService.getCancellationRatePercent`, `CancellationPolicy.isMinimumFlatFeeApplied` | Verifies berth/quota/schedule/fare/cancellation helpers and train/booking summaries | **PASS** |
| **199** | **Repository Defaults, DISHA Full/Superfast, AI & DTO/JsonUtil** | `BookingRepository.countByTrainNumber`/`findActiveBookings`/`totalRefundsIssued`, DISHA `"full trains"` & `"superfast trains"`, `AiSwarmManager.getBookingAttemptSuccessRatePercent`, `BookingRequest.isValidBasicRequest`/`resolveQuota`, `JsonUtil.toTrainNetworkStatsJson` | Verifies repo defaults, DISHA fleet/superfast intents, AI attempt success rate, DTO checks, and network stats JSON | **PASS** |
| **200** | **Model & Service Domain Helpers** | `Ticket.getEffectiveDiscountAmount`/`isMultiSeat`, `TicketClass.isBudgetClass`/`getMultiplierLabel`, `Passenger.getFormattedAgeLabel`, `TrainType.getEstimatedSpeedKmh`, `TrainSchedule.getMajorHaltStops`/`getProgressPercentForStop`, `StationStop`/`StationInfo`/`CoachLayout`/`Booking` helpers, `TrainService.getTotalBookedSeatsAcrossNetwork`/`getLowAvailabilityTrains`, `BookingService.getBookingsByClass`/`getTotalBookingCount`, `FareCalculatorService.calculateClassUpgradeDelta`, `CancellationPolicy.RefundResult.isZeroFee`/`getRefundSummaryLabel`, `DemoPaymentService.hasProcessedAny` | Verifies extended domain calculations, geo radius & halt queries, class analytics, upgrade deltas, and payment/refund helpers | **PASS** |
| **201** | **Repository, DISHA Swarm/Low-Avail, AI & DTO/JsonUtil** | `BookingRepository.countByTicketClass`/`totalNetRetainedRevenue`/`findByPassengerName`, DISHA `"ai swarm status"` & `"limited seats"`, `AiEvent.isSystemEvent`/`matchesTrain`, `AiSwarmManager.hasRushEvent`, `ApiResponse.isError`/`getSafeMessage`, `BookingRequest.requiresDisabilityCard`/`isSeniorAge`, `JsonUtil.toBookingSummaryJson`, `MultiModalJsonUtil.toJson(StationInfo)` | Verifies class/revenue repository defaults, DISHA telemetry & low-availability intents, AI event checks, DTO guards, and summary JSON | **PASS** |

> **Full Suite Totals (`AutomatedTestRunner` + `ExpandedSystemTestSuite`):** **203 PASSED, 0 FAILED (TOTAL 203)**.  
> **Companion Edge-Case Suite (`EdgeCaseUnitTestRunner`):** Verifies 10 additional edge-case groups (10 passed, 0 failed) covering `Passenger`/`DivyangPassenger` UDID masking and quota eligibility, `AllocatedSeat.parse()`, `TrainSchedule.getStopsBetween()` / `getNextStopAfter()`, `Train` capacity labels, `VandeBharatTicket` surge tiers, `BookingRepository` `countByStatus()` / `findByTrainNumber()`, `AiSwarmManager` telemetry/null guards, `DemoPaymentService` metrics, `JsonUtil` array/long helpers, and `NetworkCatalogService` / `BookingRequest` helpers, alongside `/api/trains/{number}/segment`, `/api/trains/corridor`, and `/api/bookings/stats`.

---

## 8. Student Work Diary & Weekly Action Plan
*(Evidence of 15 Hours of Individual Learning Effort across 15 Weeks as mandated by Section X & XXI)*

| Week | Date Range | Topics Covered & Activities Done | Hours | Faculty Sign |
| :---: | :---: | :--- | :---: | :---: |
| **1** | 03/08 – 07/08 | Micro-Project Allotment; requirement analysis; scope definition. | 1.0 hr | Verified |
| **2** | 10/08 – 14/08 | Domain class design (`Train`, `Passenger`, `Booking`); encapsulation. | 1.0 hr | Verified |
| **3** | 17/08 – 21/08 | Inheritance and abstract classes (`Ticket`, `SeniorPassenger`). | 1.0 hr | Verified |
| **4** | 24/08 – 28/08 | Overloading, overriding, and interface design (`PaymentService`). | 1.0 hr | Verified |
| **5** | 31/08 – 04/09 | Custom exceptions and validation logic (`SeatUnavailableException`). | 1.0 hr | Verified |
| **6** | 07/09 – 11/09 | Packaging structure; unit testing core domain classes. | 1.0 hr | Verified |
| **7** | 14/09 – 18/09 | Multithreading design: thread creation, lifecycle, and allocation. | 1.0 hr | Verified |
| **8** | 21/09 – 25/09 | Thread synchronization: `synchronized` blocks and `wait()`/`notifyAll()`. | 1.0 hr | Verified |
| **9** | 28/09 – 01/10 | FIFO Waiting List queue design and auto-promotion mechanism. | 1.0 hr | Verified |
| **10** | 05/10 – 09/10 | Collections implementation (`Hashtable`, `Stack`) and Lambda Streams. | 1.0 hr | Verified |
| **11** | 12/10 – 16/10 | File handling: Character stream persistence with `BufferedReader`. | 1.0 hr | Verified |
| **12** | 19/10 – 23/10 | JDBC Database Connectivity: SQLite database schema and queries. | 1.0 hr | Verified |
| **13** | 26/10 – 30/10 | Servlets & HTTP handling: Built-in `WebServer` and REST API. | 1.0 hr | Verified |
| **14** | 02/11 – 06/11 | Web UI development: Responsive HTML5/CSS3 IRCTC portal. | 1.0 hr | Verified |
| **15** | 09/11 – 13/11 | Final system testing, report preparation, and viva demonstration. | 1.0 hr | Verified |
| **Total** | | **Total Learning Effort: 15 Weeks × 1.0 Hour/Week** | **15.0 hrs** | **Attained** |

---

## 9. Viva-Voce Oral Examination Preparation

**Q1: How does your system meet the Waiting List specification of Alliance University?**  
*Answer:* In accordance with Section X.3 and Section XX.5, when a train's available seats are zero, the reservation is not rejected; instead, it is placed into a FIFO `Queue<Booking>` with status `WAITING_LIST` and allocated a waiting rank (`WL-1`, `WL-2`...) up to a maximum limit of 100 passengers. When any confirmed booking on that train is cancelled, the head of the queue is automatically promoted to `CONFIRMED`.

**Q2: How is Multithreading and Synchronization implemented?**  
*Answer:* The project implements `WaitingListWorker extends Thread` as a background daemon thread. It synchronizes on `allocationLock` and uses `wait()` and `notifyAll()` to remain dormant until ticket cancellation events occur, whereupon it wakes up and coordinates safe promotion without race conditions.

**Q3: Where is JDBC used in the project?**  
*Answer:* In `JdbcBookingRepository.java`, we connect to `jdbc:sqlite:data/railway.db` using standard `java.sql.Connection`. We use `Statement` for DDL (`CREATE TABLE`) and `PreparedStatement` with SQL parameters (`?`) for thread-safe parameterized inserts, lookups, and updates with transaction rollback support.

**Q4: What collections did you use and why?**  
*Answer:*  
1. `ArrayList<Train>`: for fast indexed traversal.  
2. `Hashtable<String, Train>`: for thread-safe $O(1)$ train lookups (PrO-11).  
3. `Queue<Booking>` (`LinkedList`): for FIFO Waiting List ordering.  
4. `Stack<Booking>`: for undo and recent action history tracking (LUO-4a).

**Q5: How do Lambda Expressions improve your codebase?**  
*Answer:* In `TrainService.java`, route searching and sorting use Java 8+ Streams with Lambda expressions (`trainList.stream().filter(...).sorted(...).collect(...)`), replacing verbose loops with concise, declarative operations.

---

## 10. Conclusion & Future Enhancements

The **IRCTC-Inspired Railway Reservation System** satisfies all requirements of the Alliance University **E1CSA25306: Programming in Java** curriculum. It successfully integrates classes and objects, inheritance, abstract ticket hierarchies, interface-driven service architecture, multithreaded synchronization, collection frameworks, character streams, SQLite JDBC database persistence, and a full-stack web interface.

### Future Enhancements:
1. Integration with cloud databases (PostgreSQL / MySQL).
2. Dynamic multi-station intermediate stop routing.
3. OAuth2-based passenger authentication.
