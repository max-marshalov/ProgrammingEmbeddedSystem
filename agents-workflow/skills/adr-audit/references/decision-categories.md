# Decision categories to look for

## Contents
- How to use this list
- Build and module structure
- Runtime architecture
- Inter-process and inter-module communication
- Persistence
- Concurrency model
- User interface technology
- Hardware and external system integration
- Configuration
- Testing strategy
- External dependencies
- Security

## How to use this list

Walk the codebase once per category and write every answer into the decision
backlog, even when the answer is "no decision was made" - an accidental default
that now constrains the system is still a decision worth recording. The examples
name common technologies only to make each question concrete; substitute the
stack in front of you.


### Build & Module Structure
- How many Maven/Gradle modules, and why split this way?
- Is there a parent POM and what does it centralise?
- How is the fat JAR / distribution artifact produced?
- Is the project a monorepo? Why?

### Runtime Architecture
- How many processes run at runtime? (server process, client process, background daemons)
- How are processes started? (single `main()`, Spring Boot bootstrap, custom launcher)
- What is the lifetime model of each process?

### Inter-Process / Inter-Module Communication
- What transport is used between processes? (ZeroMQ, REST, raw TCP, shared memory, pipes)
- What messaging patterns are used? (Pub/Sub, RPC, Request/Reply, Push/Pull)
- What serialisation format? (JSON via Jackson, Protobuf, YAML, raw bytes)
- Is there a broker/proxy, or direct peer-to-peer?

### Persistence
- Where is state stored? (SQLite via JDBC, flat files, in-memory only, no persistence)
- Is there an ORM or raw JDBC?
- What is the schema migration strategy?

### Concurrency Model
- What threading model is used in the server?
- What threading model is used in the UI? (JavaFX Application Thread, background tasks)
- How are ZeroMQ sockets owned? (one socket per thread rule)
- Are there thread pools? Who owns them?

### UI Technology
- Why JavaFX? What alternatives were considered?
- How is the UI bootstrapped? (Spring Boot + JavaFX integration pattern)
- How does data flow from backend services to UI components? (Properties, events, polling)

### Hardware Integration
- What physical devices are integrated?
- What protocol is used per device? (UART/serial, I2C, custom binary frame)
- How is the device abstraction modelled? (interface + impl + mock)

### Configuration
- How is application configuration loaded? (YAML, properties files, environment variables)
- Is there a central config object or scattered properties?
- How are runtime properties (robot parameters) transmitted and stored?

### Testing Strategy
- What level of testing exists? (unit, integration, none)
- How is hardware-dependent code tested? (mock devices, simulators)
- What test framework is used?

### External Dependencies
- Why was each significant third-party library chosen?
- What alternatives were available at the time?
- Are there version pinning or compatibility constraints?

### Security
- Is there authentication between client and server?
- Is the communication channel encrypted?
- Are there any explicit security decisions (or explicit decisions to not implement security)?