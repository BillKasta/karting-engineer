# Karting Engineer

An endurance karting race engineering assistant designed to provide
live timing, pit stop management, kart performance analysis and
race regulation monitoring through a real-time web dashboard.

## Project Status

Current version: V0.2

The application currently operates using a simulated timing provider.
Integration with real-world live timing systems is planned for
future releases.

## Features

### Live Timing

- Real-time race standings
- Team positions and kart numbers
- Lap counting
- Last lap and best lap times
- Gap and interval calculations
- Fastest lap highlighting
- WebSocket-based live updates

### Race Simulation

- Simulated endurance races
- Realistic lap time generation
- Start, pause, resume and reset controls
- Adjustable simulation speed (x1, x2, x5, x10)
- Individual kart performance characteristics

### Race Configuration

- Configurable number of pit lanes (1-10)
- Optional minimum stint duration
- Optional maximum stint duration
- Mandatory minimum pit time
- Optional minimum number of pit stops
- Automatic or manual initial kart configuration

### Pit Lane Management

- FIFO-based kart queues
- Real-time kart availability
- Manual pit stop registration
- Automatic kart replacement
- Pit lane selection
- Kart performance statistics

### Kart Performance Analysis

- Best lap time per kart stint
- Average lap time per kart stint
- Kart stint history
- Exclusion of pit laps from kart performance statistics

### My Team

- Selection of the monitored team
- Highlighted team in the live timing table
- Ability to change the monitored team
- Dedicated pit timer
- Dedicated stint monitor
- Mandatory pit stop counter

### Race Regulation Monitoring

- Minimum pit time monitoring
- Minimum stint warnings
- Maximum stint warnings
- Two-minute and one-minute warnings
- Maximum stint limit notification
- Remaining mandatory pit stops

Stint warnings are displayed exclusively for the selected team
and do not prevent manual pit stop registration.

## Technology Stack

### Backend

- Java 21
- Spring Boot 4.2.0
- Spring Web MVC
- Spring WebSocket
- Spring Validation
- Maven
- REST API

### Frontend

- HTML5
- CSS3
- JavaScript
- WebSocket API
- Fetch API

### Development Tools

- IntelliJ IDEA
- Git
- GitHub

## Architecture

The application follows a layered architecture that separates
race simulation, business logic, API controllers and presentation.

```mermaid
flowchart TD
    A[Race Simulation Engine] --> B[Service Layer]
    B --> C[REST API Controllers]
    B --> D[WebSocket Handler]
    C <--> E[Web Dashboard]
    D --> E
```

The timing provider abstraction is designed to support future
integration with external live timing systems.

## Project Structure

```text
karting-engineer/
├── .mvn/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/kartingengineer/app/
│   │   │       ├── config/
│   │   │       ├── controller/
│   │   │       ├── dto/
│   │   │       ├── model/
│   │   │       ├── provider/
│   │   │       ├── service/
│   │   │       ├── simulation/
│   │   │       └── websocket/
│   │   └── resources/
│   │       ├── static/
│   │       │   ├── index.html
│   │       │   ├── style.css
│   │       │   └── app.js
│   │       └── application.yaml
│   └── test/
├── .gitignore
├── mvnw
├── mvnw.cmd
├── pom.xml
└── README.md
```

## Getting Started

### Prerequisites

- Java Development Kit (JDK) 21
- Git
- Internet connection for initial Maven dependency downloads

A separate Maven installation is not required because the
project includes the Maven Wrapper.

### Build the Application

Windows:

```powershell
.\mvnw.cmd clean compile
```

Linux / macOS:

```bash
./mvnw clean compile
```

### Run the Application

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux / macOS:

```bash
./mvnw spring-boot:run
```

Open the following address in your browser:

http://localhost:8080

### Run Tests

Windows:

```powershell
.\mvnw.cmd clean test
```

Linux / macOS:

```bash
./mvnw clean test
```

## How to Use

1. Open the web dashboard.
2. Configure the race regulations and pit lanes.
3. Select your team.
4. Start the race simulation.
5. Monitor live timing and kart performance.
6. Register pit stops using the PIT buttons.
7. Monitor stint duration and mandatory pit stops.
8. Adjust simulation speed when required.

## REST API

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/simulation/race` | Current race information |
| POST | `/api/simulation/start` | Start the race |
| POST | `/api/simulation/pause` | Pause the race |
| POST | `/api/simulation/resume` | Resume the race |
| POST | `/api/simulation/reset` | Reset the race |
| POST | `/api/simulation/speed/{speed}` | Set simulation speed |
| GET | `/api/timing/standings` | Current race standings |
| GET | `/api/race/configuration` | Current race configuration |
| POST | `/api/race/configuration` | Configure the race |
| GET | `/api/pits/lanes` | Current pit lane queues |
| POST | `/api/pits/stop/{teamId}/{laneNumber}` | Register pit stop |
| GET | `/api/pits/history` | Pit stop history |
| GET | `/api/karts/{kartNumber}/history` | Kart stint history |
| GET | `/api/my-team` | Selected team |
| POST | `/api/my-team/select/{teamId}` | Select monitored team |
| GET | `/api/my-team/pit-timer` | Pit timer |
| GET | `/api/my-team/pit-counter` | Mandatory pit stop counter |
| GET | `/api/my-team/stint` | Current stint information |
| GET | `/api/my-team/stint-warnings` | Maximum stint warnings |

### WebSocket

The dashboard receives real-time race snapshots through:

```text
/ws/timing
```

Snapshots include race information, standings, pit lanes,
selected team, pit timer, stint status and pit stop counter.

## Current Limitations

- Timing data is currently simulated.
- Race data is stored in memory.
- Race configuration and team selection are shared by connected clients.
- Actual pit entry timestamps are not available.
- Driver changes are currently assumed to occur during kart changes.
- The application has not yet been validated in a real endurance race.

## Development Roadmap

### V0.1 - Basic Race Simulation

- [x] Race simulation engine
- [x] Live timing
- [x] WebSocket communication
- [x] Simulation controls

### V0.2 - Pit Management and Race Regulations

- [x] Race configuration
- [x] FIFO pit lane management
- [x] Kart performance statistics
- [x] My Team selection
- [x] Pit timer
- [x] Stint monitoring
- [x] Mandatory pit stop counter
- [x] Minimum and maximum stint warnings

### V0.3 - Real Live Timing Integration

- [ ] External timing provider integration
- [ ] Real-time timing data processing
- [ ] Live timing provider adapters
- [ ] Testing with real race data

### V0.4 - Race Strategy

- [ ] Kart performance comparison
- [ ] Pit lane recommendations
- [ ] Pit stop strategy assistance
- [ ] Stint strategy optimization

## Project Purpose

This project was developed as a personal software engineering
project combining backend development, real-time communication,
race simulation and motorsport data analysis.

The long-term goal is to create a practical race engineering
assistant for endurance rental karting events.