"use strict";

const $ = id => document.getElementById(id);

const MAX_DASHBOARD_AGE = 3500;

const PREPARATION_API = "/api/live/configuration/preparation";

let socket = null;
let socketConnected = false;
let reconnectTimer = null;

let commandPending = false;
let pageLeaving = false;

let lastDashboardSnapshot = null;
let lastDashboardReceivedAt = 0;
let connectionGeneration = -1;

let preparationState = null;
let preparationLoading = false;
let preparationRevision = 0;

let pendingPitRequest = null;
let stintStartContext = null;
let configurationContext = null;

let warningContext = null;
let seenWarningIds = new Set();

let timingSignature = "";
let pitSignature = "";


// ======================================================
// INITIALIZATION
// ======================================================

async function initialize() {

    bindEvents();

    try {

        const mode = await request("/api/mode");

        if (mode.operatingMode !== "LIVE") {
            window.location.replace("/");
            return;
        }

        connectDashboardSocket();

        await refreshPreparation();

    } catch (error) {

        showError(error.message);
        scheduleReconnect();
    }

    renderInitialPitInputs();

    setInterval(updateDataAge, 500);
    setInterval(checkOperatingMode, 2000);
    setInterval(refreshPreparation, 1000);
}

function bindEvents() {

    $("liveConnectionForm").addEventListener(
        "submit", connectProvider
    );

    $("disconnectButton").addEventListener(
        "click", disconnectProvider
    );

    $("simulationModeButton").addEventListener(
        "click", switchToSimulation
    );

    $("configurationButton").addEventListener(
        "click", openConfiguration
    );

    $("configurationForm").addEventListener(
        "submit", saveConfiguration
    );

    $("resetConfigurationButton").addEventListener(
        "click", resetConfiguration
    );

    $("laneCountInput").addEventListener(
        "input", renderInitialPitInputs
    );

    $("changeMyTeamButton").addEventListener(
        "click", clearMyTeam
    );

    $("continuePitButton").addEventListener(
        "click", continuePitStop
    );

    $("cancelStintWarningButton").addEventListener(
        "click", cancelPendingPit
    );

    $("setStintStartButton").addEventListener(
        "click", openStintStart
    );

    $("stintStartForm").addEventListener(
        "submit", saveStintStart
    );

    document.querySelectorAll("[data-close]")
        .forEach(button => {

            button.addEventListener("click", () => {

                const id = button.dataset.close;

                closeDialog(id);

                if (id === "pitDialog") {
                    pendingPitRequest = null;
                }
            });
        });

    $("pitDialog").addEventListener("cancel", () => {
        pendingPitRequest = null;
    });

    $("minimumStintWarningDialog")
        .addEventListener("cancel", () => {
            pendingPitRequest = null;
        });

    window.addEventListener("pagehide", () => {

        pageLeaving = true;

        clearTimeout(reconnectTimer);

        if (socket) {
            socket.close();
        }
    });

    window.addEventListener("pageshow", event => {

        if (event.persisted) {
            window.location.reload();
        }
    });
}


// ======================================================
// WEBSOCKET
// ======================================================

function connectDashboardSocket() {

    if (pageLeaving) {
        return;
    }

    if (socket && (
        socket.readyState === WebSocket.OPEN ||
        socket.readyState === WebSocket.CONNECTING
    )) {
        return;
    }

    const protocol =
        window.location.protocol === "https:"
            ? "wss:"
            : "ws:";

    const currentSocket = new WebSocket(
        `${protocol}//${window.location.host}/ws/live-timing`
    );

    socket = currentSocket;

    setDashboardConnection("CONNECTING");

    currentSocket.onopen = () => {

        if (socket !== currentSocket || pageLeaving) {
            return;
        }

        socketConnected = true;

        setDashboardConnection("CONNECTED");

        updateControls();

        refreshPreparation();
    };

    currentSocket.onmessage = event => {

        if (socket !== currentSocket || pageLeaving) {
            return;
        }

        try {

            const snapshot = JSON.parse(event.data);

            if (snapshot.operatingMode !== "LIVE") {
                return;
            }

            if (
                snapshot.connectionGeneration <
                connectionGeneration
            ) {
                return;
            }

            const previousContext =
                getRaceContext(lastDashboardSnapshot);

            const nextContext =
                getRaceContext(snapshot);

            if (
                snapshot.connectionGeneration >
                connectionGeneration ||

                (
                    previousContext &&
                    nextContext &&
                    !sameContext(previousContext, nextContext)
                )
            ) {

                invalidateRaceUi();

                preparationRevision++;

                preparationState = null;

                connectionGeneration =
                    snapshot.connectionGeneration;
            }

            lastDashboardSnapshot = snapshot;
            lastDashboardReceivedAt = Date.now();

            renderDashboard(snapshot);

        } catch (error) {

            console.error(
                "Invalid dashboard snapshot", error
            );
        }
    };

    currentSocket.onclose = () => {

        if (socket !== currentSocket) {
            return;
        }

        socketConnected = false;

        lastDashboardSnapshot = null;
        preparationState = null;
        preparationRevision++;

        invalidateRaceUi();
        clearDashboard();

        $("providerStatus").textContent = "UNKNOWN";

        setDashboardConnection("DISCONNECTED");

        updateControls();

        scheduleReconnect();
    };

    currentSocket.onerror = () => {
        currentSocket.close();
    };
}

function scheduleReconnect() {

    if (pageLeaving) {
        return;
    }

    clearTimeout(reconnectTimer);

    reconnectTimer = setTimeout(async () => {

        try {

            const mode = await request("/api/mode");

            if (mode.operatingMode !== "LIVE") {
                window.location.replace("/");
                return;
            }

            connectionGeneration = -1;

            connectDashboardSocket();

        } catch (error) {

            scheduleReconnect();
        }

    }, 2000);
}

function setDashboardConnection(status) {

    const element = $("dashboardConnection");

    element.textContent = status;

    element.className =
        status === "CONNECTED"
            ? "success-text"
            : status === "DISCONNECTED"
                ? "danger-text"
                : "warning-text";
}

async function checkOperatingMode() {

    if (pageLeaving || commandPending) {
        return;
    }

    try {

        const mode = await request("/api/mode");

        if (mode.operatingMode !== "LIVE") {

            pageLeaving = true;

            window.location.replace("/");
        }

    } catch (error) {

        // WebSocket handles temporary connection loss.
    }
}


// ======================================================
// PROVIDER CONNECTION
// ======================================================

async function connectProvider(event) {

    event.preventDefault();

    if (commandPending) {
        return;
    }

    const url = $("liveTimingUrl").value.trim();

    if (!url) {

        showError("Enter a live timing URL.");
        return;
    }

    if (lastDashboardSnapshot?.configuration?.configured) {

        if (!window.confirm(
            "Changing the connection will clear the active " +
            "race configuration and history. Continue?"
        )) {
            return;
        }
    }

    await executeCommand(async () => {

        await request("/api/mode/live/detect", {
            method: "POST",
            body: JSON.stringify({ url })
        });

        await request("/api/mode/live/connect", {
            method: "POST",
            body: JSON.stringify({ url })
        });

        invalidateRaceUi();

        lastDashboardSnapshot = null;

        $("liveConnectionMessage").textContent =
            "Connection requested. Waiting for provider data.";
    });
}

async function disconnectProvider() {

    if (lastDashboardSnapshot?.configuration?.configured) {

        if (!window.confirm(
            "Disconnecting will clear the active race " +
            "configuration and history. Continue?"
        )) {
            return;
        }
    }

    await executeCommand(async () => {

        const result = await request(
            "/api/mode/live/disconnect",
            { method: "POST" }
        );

        invalidateRaceUi();

        lastDashboardSnapshot = null;

        if (result?.status === "ERROR") {

            throw new Error(
                result.message || "Disconnection failed"
            );
        }
    });
}

async function switchToSimulation() {

    if (
        lastDashboardSnapshot?.configuration?.configured ||
        preparationState?.draft
    ) {

        if (!window.confirm(
            "Leave Live Mode? Active race history will be cleared. " +
            "Any unactivated configuration will remain saved."
        )) {
            return;
        }
    }

    await executeCommand(async () => {

        const result = await request(
            "/api/mode/live/disconnect",
            { method: "POST" }
        );

        if (result?.status === "ERROR") {

            throw new Error(
                result.message || "Disconnection failed"
            );
        }

        await request("/api/mode", {

            method: "POST",

            body: JSON.stringify({
                operatingMode: "SIMULATION"
            })
        });

        pageLeaving = true;

        if (socket) {
            socket.close();
        }

        window.location.replace("/");
    });
}


// ======================================================
// RACE PREPARATION
// ======================================================

async function refreshPreparation() {

    if (
        pageLeaving ||
        commandPending ||
        preparationLoading
    ) {
        return;
    }

    preparationLoading = true;

    const revision = preparationRevision;

    try {

        const result = await request(PREPARATION_API);

        if (
            revision !== preparationRevision ||
            commandPending ||
            pageLeaving
        ) {
            return;
        }

        preparationState = result;

        renderConfiguration(
            lastDashboardSnapshot?.configuration
        );

        renderPitLanes(
            lastDashboardSnapshot?.pitState
        );

    } catch (error) {

        if (revision === preparationRevision) {

            preparationState = null;

            renderConfiguration(
                lastDashboardSnapshot?.configuration
            );
        }

    } finally {

        preparationLoading = false;

        updateControls();
    }
}

async function openConfiguration() {

    if (commandPending) {
        return;
    }

    clearLocalError("configurationError");

    await executeCommand(async () => {

        preparationState = await request(PREPARATION_API);

        const active =
            preparationState.activeConfiguration;

        const rules =
            active?.configured
                ? active.configuration
                : preparationState.draft;

        configurationContext = {

            active: active?.configured === true,

            connectionGeneration:
            active?.connectionGeneration,

            sessionId: active?.sessionId,

            sessionName: active?.sessionName
        };

        if (rules) {

            $("laneCountInput").value =
                rules.pitLaneCount;

            $("minPitInput").value =
                rules.minPitSeconds;

            $("minStintInput").value =
                rules.minStintMinutes ?? "";

            $("maxStintInput").value =
                rules.maxStintMinutes ?? "";

            $("minimumPitStopsInput").value =
                rules.minimumPitStops ?? "";

            renderInitialPitInputs();

            rules.initialPitKarts.forEach((lane, index) => {

                $(`pitLaneInput${index}`).value =
                    lane.join(", ");
            });

        } else {

            $("laneCountInput").value = 1;

            $("minPitInput").value = 120;

            $("minStintInput").value = "";

            $("maxStintInput").value = "";

            $("minimumPitStopsInput").value = "";

            $("initialPitKarts").replaceChildren();

            renderInitialPitInputs();
        }

        setConfigurationEditable(
            !active?.configured
        );

        $("resetConfigurationButton").hidden =
            !active?.configured &&
            !preparationState.draft;

        if (
            preparationState.status ===
            "CONFIGURATION_CONFLICT"
        ) {

            showLocalError(
                "configurationError",
                preparationState.message
            );
        }

        $("configurationDialog").showModal();

    });
}

function setConfigurationEditable(editable) {

    $("configurationForm")
        .querySelectorAll("input, select")
        .forEach(input => {

            input.disabled = !editable;
        });

    $("saveConfigurationButton").disabled =
        !editable;
}

function renderInitialPitInputs() {

    const container = $("initialPitKarts");

    const previousValues =
        [...container.querySelectorAll("input")]
            .map(input => input.value);

    container.replaceChildren();

    const laneCount =
        Number($("laneCountInput").value);

    if (
        !Number.isInteger(laneCount) ||
        laneCount < 1 ||
        laneCount > 10
    ) {
        return;
    }

    for (let i = 0; i < laneCount; i++) {

        const label = document.createElement("label");

        label.textContent = `Pit Lane ${i + 1}`;

        label.htmlFor = `pitLaneInput${i}`;

        const input = document.createElement("input");

        input.id = `pitLaneInput${i}`;

        input.type = "text";

        input.placeholder = "e.g. 13, 22, 23";

        input.value = previousValues[i] || "";

        input.required = true;

        container.append(label, input);
    }
}

function readConfigurationForm() {

    const laneCount =
        Number($("laneCountInput").value);

    if (
        !Number.isInteger(laneCount) ||
        laneCount < 1 ||
        laneCount > 10
    ) {

        throw new Error(
            "Pit lane count must be between 1 and 10."
        );
    }

    const initialPitKarts = [];

    const usedKarts = new Set();

    for (let i = 0; i < laneCount; i++) {

        const values = $(`pitLaneInput${i}`)
            .value
            .split(",")
            .map(value => value.trim());

        const lane = values.map(value => {

            if (!/^\d+$/.test(value)) {

                throw new Error(
                    "Kart numbers must be positive integers."
                );
            }

            const number = Number(value);

            if (
                !Number.isSafeInteger(number) ||
                number <= 0 ||
                number > 2147483647
            ) {

                throw new Error("Invalid kart number.");
            }

            if (usedKarts.has(number)) {

                throw new Error(
                    `Duplicate kart number: ${number}`
                );
            }

            usedKarts.add(number);

            return number;
        });

        initialPitKarts.push(lane);
    }

    const configuration = {

        pitLaneCount: laneCount,

        minPitSeconds:
            Number($("minPitInput").value),

        minStintMinutes:
            optionalNumber("minStintInput"),

        maxStintMinutes:
            optionalNumber("maxStintInput"),

        minimumPitStops:
            optionalNumber("minimumPitStopsInput"),

        initialPitKarts
    };

    const min = configuration.minStintMinutes;
    const max = configuration.maxStintMinutes;

    if (min != null && max != null && min > max) {

        throw new Error(
            "Minimum stint cannot exceed maximum stint."
        );
    }

    return configuration;
}

async function saveConfiguration(event) {

    event.preventDefault();

    clearLocalError("configurationError");

    try {

        const configuration =
            readConfigurationForm();

        await executeCommand(async () => {

            const result = await request(
                PREPARATION_API,
                {
                    method: "POST",

                    body: JSON.stringify(configuration)
                }
            );

            preparationState = result;

            pitSignature = "";

            renderConfiguration(
                lastDashboardSnapshot?.configuration
            );

            renderPitLanes(
                lastDashboardSnapshot?.pitState
            );

            if (
                result.status ===
                "CONFIGURATION_CONFLICT"
            ) {

                showLocalError(
                    "configurationError",
                    result.message ||
                    "Kart configuration conflict."
                );

                $("resetConfigurationButton").hidden =
                    false;

                return;
            }

            $("configurationDialog").close();

        }, "configurationError");

    } catch (error) {

        showLocalError(
            "configurationError", error.message
        );
    }
}

async function resetConfiguration() {

    if (!window.confirm(
        "Reset the current race configuration?"
    )) {
        return;
    }

    await executeCommand(async () => {

        const current = await request(PREPARATION_API);

        const active = current.activeConfiguration;

        if (active?.configured) {

            if (
                !configurationContext?.active ||

                active.connectionGeneration !==
                configurationContext.connectionGeneration ||

                active.sessionId !==
                configurationContext.sessionId ||

                active.sessionName !==
                configurationContext.sessionName
            ) {

                throw new Error(
                    "The configuration has changed. " +
                    "Close and reopen Race Configuration."
                );
            }

            await request(
                "/api/live/configuration",
                { method: "DELETE" }
            );

        } else {

            await request(
                PREPARATION_API,
                { method: "DELETE" }
            );
        }

        preparationState =
            await request(PREPARATION_API);

        lastDashboardSnapshot = null;

        pitSignature = "";

        $("configurationDialog").close();

        renderConfiguration(null);

        renderPitLanes(null);

    }, "configurationError");
}

function optionalNumber(id) {

    const value = $(id).value.trim();

    return value === "" ? null : Number(value);
}


// ======================================================
// DASHBOARD RENDERING
// ======================================================

function renderDashboard(snapshot) {

    renderConnection(snapshot.connectionInfo);

    const race = snapshot.raceSnapshot;

    const connected =
        snapshot.connectionInfo?.status === "CONNECTED";

    if (race && connected) {

        renderRace(race);

    } else {

        clearRaceData();
    }

    renderConfiguration(snapshot.configuration);

    renderMyTeam(snapshot.myTeam);

    renderPitLanes(snapshot.pitState);

    renderPitTimer(snapshot.pitTimer);

    renderStint(snapshot.stintStatus);

    renderPitCounter(snapshot.pitStopCounter);

    renderWarnings(snapshot);

    if (race && connected) {

        renderTimingTable(snapshot);
    }

    updateDataAge();

    updateControls();
}

function renderConnection(info) {

    $("providerName").textContent =
        info?.providerType === "SIMULATION"
            ? "—"
            : info?.providerType || "—";

    const status = info?.status || "UNKNOWN";

    const element = $("providerStatus");

    element.textContent = status;

    element.className =
        status === "CONNECTED"
            ? "success-text"
            : ["ERROR", "DISCONNECTED"].includes(status)
                ? "danger-text"
                : "warning-text";

    $("liveConnectionMessage").textContent =
        info?.message || "";
}

function renderRace(race) {

    $("sessionName").textContent =
        race.sessionName || "Live Session";

    $("sessionType").textContent =
        formatStatus(race.sessionType);

    $("liveElapsedTime").textContent =
        formatRaceTime(race.elapsedTimeMillis);

    $("liveRemainingTime").textContent =
        formatRaceTime(race.remainingTimeMillis);

    $("liveSessionStatus").textContent =
        formatStatus(race.sessionStatus);

    $("participantCount").textContent =
        race.entries?.length ?? 0;
}

function renderConfiguration(configuration) {

    const element = $("configurationStatus");

    if (configuration?.configured) {

        const rules = configuration.configuration;

        element.textContent =
            `${rules.pitLaneCount} Pit Lane(s)` +
            ` | Minimum Pit Time: ${rules.minPitSeconds}s` +
            ` | Min Stint: ${rules.minStintMinutes ?? "—"}` +
            ` | Max Stint: ${rules.maxStintMinutes ?? "—"}`;

        element.className = "success-text";

        return;
    }

    const draft = preparationState?.draft;

    if (draft) {

        element.textContent =
            `${draft.pitLaneCount} Pit Lane(s)` +
            ` | Minimum Pit Time: ${draft.minPitSeconds}s` +
            ` | ${preparationState.message}`;

        element.className =
            preparationState.status ===
            "CONFIGURATION_CONFLICT"
                ? "danger-text"
                : "warning-text";

        return;
    }

    if (preparationState?.status === "ACTIVE") {

        element.textContent =
            "Configuration activated. Waiting for dashboard update.";

        element.className = "warning-text";

        return;
    }

    element.textContent =
        "Race configuration required";

    element.className = "muted-text";
}


// ======================================================
// TIMING TABLE
// ======================================================

function renderTimingTable(snapshot) {

    const entries = [
        ...(snapshot.raceSnapshot?.entries || [])
    ];

    entries.sort((a, b) =>

        (a.position ?? Number.MAX_SAFE_INTEGER) -
        (b.position ?? Number.MAX_SAFE_INTEGER)
    );

    const selectedId =
        snapshot.myTeam?.selected
            ? snapshot.myTeam.participantId
            : null;

    const activePitIds = new Set(

        (snapshot.pitState?.activePitStops || [])
            .map(stop => stop.participantId)
    );

    const canPit =
        isPitActionAvailable(snapshot) &&
        !commandPending;

    const canSelect =
        hasFreshRaceData() &&
        !commandPending;

    const signature = JSON.stringify({

        entries,
        selectedId,
        activePitIds: [...activePitIds],
        canPit,
        canSelect
    });

    if (signature === timingSignature) {
        return;
    }

    timingSignature = signature;

    $("myTeamColumn").hidden =
        selectedId !== null;

    const body = $("liveTimingBody");

    body.replaceChildren();

    if (entries.length === 0) {

        showEmptyTiming("No participants available.");
        return;
    }

    const bestTimes = entries
        .map(entry => entry.bestLapMillis)
        .filter(time =>
            typeof time === "number" && time > 0
        );

    const fastest =
        bestTimes.length > 0
            ? Math.min(...bestTimes)
            : null;

    for (const entry of entries) {

        const row = document.createElement("tr");

        const isMyTeam =
            entry.participantId === selectedId;

        const inPit =
            activePitIds.has(entry.participantId);

        if (isMyTeam) {
            row.classList.add("my-team-row");
        }

        if (inPit) {
            row.classList.add("in-pit-row");
        }

        appendCell(row, entry.position);

        const name = appendCell(
            row,
            `${isMyTeam ? "★ " : ""}${getParticipantName(entry)}`
        );

        if (isMyTeam) {
            name.classList.add("my-team-name");
        }

        appendCell(row, entry.kartNumber);
        appendCell(row, entry.totalLaps);

        appendCell(
            row,
            formatLapTime(entry.lastLapMillis)
        );

        const bestCell = appendCell(
            row,
            formatLapTime(entry.bestLapMillis)
        );

        if (
            fastest !== null &&
            entry.bestLapMillis === fastest
        ) {

            bestCell.classList.add("fastest-lap");
        }

        appendCell(row, formatGap(entry.gap));
        appendCell(row, formatGap(entry.interval));

        const pitCell = document.createElement("td");

        const pitButton = document.createElement("button");

        pitButton.type = "button";
        pitButton.className = "pit-button";

        pitButton.textContent =
            inPit ? "IN PIT" : "PIT";

        pitButton.disabled =

            !canPit ||
            inPit ||
            entry.kartNumber == null ||
            entry.kartNumber <= 0 ||
            entry.totalLaps == null;

        pitButton.addEventListener("click", () => {

            handlePitClick(entry.participantId);
        });

        pitCell.append(pitButton);

        row.append(pitCell);

        if (selectedId === null) {

            const teamCell = document.createElement("td");

            const teamButton =
                document.createElement("button");

            teamButton.type = "button";

            teamButton.textContent = "MY TEAM";

            teamButton.className = "select-team-button";

            teamButton.disabled = !canSelect;

            teamButton.addEventListener("click", () => {

                selectMyTeam(entry.participantId);
            });

            teamCell.append(teamButton);

            row.append(teamCell);
        }

        body.append(row);
    }
}

function appendCell(row, value) {

    const cell = document.createElement("td");

    cell.textContent = value ?? "—";

    row.append(cell);

    return cell;
}

function showEmptyTiming(message) {

    const row = document.createElement("tr");
    const cell = document.createElement("td");

    cell.colSpan =
        $("myTeamColumn").hidden ? 9 : 10;

    cell.className = "empty-message";
    cell.textContent = message;

    row.append(cell);

    $("liveTimingBody").replaceChildren(row);
}

function getParticipantName(entry) {

    if (
        entry.teamName &&
        entry.driverName &&
        entry.teamName !== entry.driverName
    ) {

        return `${entry.teamName} / ${entry.driverName}`;
    }

    return entry.teamName ||
        entry.driverName ||
        `Participant ${entry.participantId}`;
}


// ======================================================
// MY TEAM
// ======================================================

async function selectMyTeam(participantId) {

    if (!hasFreshRaceData()) {

        showError("Fresh timing data is unavailable.");
        return;
    }

    const context =
        getRaceContext(lastDashboardSnapshot);

    await executeCommand(async () => {

        await request("/api/live/my-team/select", {

            method: "POST",

            body: JSON.stringify({

                ...context,
                participantId
            })
        });

        seenWarningIds.clear();
    });
}

async function clearMyTeam() {

    await executeCommand(async () => {

        await request("/api/live/my-team", {

            method: "DELETE"
        });

        seenWarningIds.clear();

        $("stintWarningNotice").hidden = true;
    });
}

function renderMyTeam(team) {

    const selected = team?.selected === true;

    $("myTeamPanel").hidden = !selected;

    $("pitSection").hidden = false;

    $("myTeamColumn").hidden = selected;

    $("changeMyTeamButton").hidden = !selected;

    document.querySelector(".dashboard-layout")
        .classList.remove("my-team-selected");

    if (!selected) {
        return;
    }

    $("myTeamName").textContent =
        team.teamName ||
        team.driverName ||
        `Participant ${team.participantId}`;

    $("myTeamKart").textContent =
        team.available
            ? `Kart #${team.kartNumber ?? "—"}`
            : "Team data unavailable";
}


// ======================================================
// PIT LANES
// ======================================================

function renderPitLanes(state) {

    const container = $("pitLanes");

    let lanes = [];

    let preview = false;

    if (state?.configured) {

        lanes = state.pitLanes || [];

    } else if (preparationState?.draft) {

        preview = true;

        lanes = preparationState.draft.initialPitKarts
            .map((lane, index) => ({

                laneNumber: index + 1,

                karts: lane.map(kartNumber => ({

                    kartNumber,

                    bestLapMillis: null,

                    averageLapMillis: null,

                    recordedLaps: 0
                }))
            }));
    }

    $("pitLaneCount").textContent =
        `${lanes.length} Lanes`;

    const signature = JSON.stringify({
        lanes,
        preview,
        status: preparationState?.status
    });

    if (signature === pitSignature) {
        return;
    }

    pitSignature = signature;

    container.replaceChildren();

    if (lanes.length === 0) {

        appendText(
            container,
            "Configure the race to initialize pit lanes.",
            "empty-message"
        );

        return;
    }

    for (const lane of lanes) {

        const column = document.createElement("div");

        column.className = "pit-lane";

        const title = document.createElement("h3");

        title.textContent = `LANE ${lane.laneNumber}`;

        column.append(title);

        const reversed = [...lane.karts].reverse();

        reversed.forEach((kart, index) => {

            const card = document.createElement("div");

            card.className = "pit-kart";

            const isNext =
                index === reversed.length - 1;

            if (isNext) {

                card.classList.add("next-kart");
            }

            const number = document.createElement("div");

            number.className = "pit-kart-number";

            number.textContent = `#${kart.kartNumber}`;

            card.append(number);

            appendKartStat(
                card,
                "BEST LAP",
                formatLapTime(kart.bestLapMillis),
                true
            );

            appendKartStat(
                card,
                "AVERAGE LAP",
                formatLapTime(kart.averageLapMillis),
                false
            );

            if (isNext) {

                appendText(
                    card,
                    "NEXT KART",
                    "next-kart-label"
                );
            }

            column.append(card);
        });

        appendText(
            column,
            "↓ EXIT",
            "lane-direction"
        );

        container.append(column);
    }
}

function appendKartStat(parent, label, value, best) {

    const stat = document.createElement("div");

    stat.className = "kart-stat";

    const title = document.createElement("span");

    title.className = "kart-stat-label";

    title.textContent = label;

    const result = document.createElement("span");

    result.className =
        `kart-stat-value${best ? " best" : ""}`;

    result.textContent = value;

    stat.append(title, result);

    parent.append(stat);
}

function appendText(parent, value, className = "") {

    const element = document.createElement("p");

    element.textContent = value;

    element.className = className;

    parent.append(element);
}
// ======================================================
// PIT STOP DECLARATION
// ======================================================

async function handlePitClick(participantId) {

    if (commandPending) {
        return;
    }

    const snapshot = lastDashboardSnapshot;

    if (!isPitActionAvailable(snapshot)) {

        showError("Pit stop data is unavailable.");
        return;
    }

    const participant = snapshot.raceSnapshot.entries
        .find(entry =>
            entry.participantId === participantId
        );

    if (!participant) {

        showError("Participant is unavailable.");
        return;
    }

    const context = getRaceContext(snapshot);

    const pitRequest = {

        ...context,

        participantId,

        expectedKartNumber: participant.kartNumber,

        expectedTotalLaps: participant.totalLaps,

        laneNumber: null
    };

    const name = getParticipantName(participant);

    await executeCommand(async () => {

        const warning = await request(
            "/api/live/pits/warning/" +
            encodeURIComponent(participantId)
        );

        requireMatchingContext(context);

        if (!isPitActionAvailable(lastDashboardSnapshot)) {

            throw new Error(
                "Fresh pit data is unavailable."
            );
        }

        if (warning.warningRequired) {

            pendingPitRequest = {

                request: pitRequest,
                teamName: name
            };

            $("minimumStintWarningMessage").textContent =

                `${name}: ${warning.message}. ` +

                (warning.remainingMillis == null
                    ? ""
                    : `Remaining: ${
                        formatRaceTime(warning.remainingMillis)
                    }`);

            $("minimumStintWarningDialog").showModal();

        } else {

            await proceedToPit(pitRequest, name);
        }
    });
}

async function continuePitStop() {

    const pending = pendingPitRequest;

    pendingPitRequest = null;

    closeDialog("minimumStintWarningDialog");

    if (!pending) {
        return;
    }

    await executeCommand(async () => {

        await proceedToPit(
            pending.request,
            pending.teamName
        );
    });
}

function cancelPendingPit() {

    pendingPitRequest = null;

    closeDialog("minimumStintWarningDialog");
    closeDialog("pitDialog");
}

async function proceedToPit(pitRequest, teamName) {

    requireMatchingContext(pitRequest);

    if (!isPitActionAvailable(lastDashboardSnapshot)) {

        throw new Error(
            "Fresh pit data is unavailable."
        );
    }

    const participant =
        lastDashboardSnapshot.raceSnapshot.entries
            .find(entry =>
                entry.participantId ===
                pitRequest.participantId
            );

    if (
        !participant ||

        participant.kartNumber !==
        pitRequest.expectedKartNumber ||

        participant.totalLaps !==
        pitRequest.expectedTotalLaps
    ) {

        throw new Error(
            "Participant data changed. Press PIT again."
        );
    }

    const lanes =
        lastDashboardSnapshot.pitState.pitLanes;

    if (lanes.length === 1) {

        await performPitStop({

            ...pitRequest,

            laneNumber: lanes[0].laneNumber
        });

        return;
    }

    pendingPitRequest = {

        request: pitRequest,
        teamName
    };

    $("pitDialogTeam").textContent =
        `${teamName} — Kart #${participant.kartNumber}`;

    const options = $("pitLaneOptions");

    options.replaceChildren();

    for (const lane of lanes) {

        const nextKart = lane.karts[0];

        const button = document.createElement("button");

        button.type = "button";

        button.className = "lane-option";

        button.disabled = !nextKart;

        button.textContent =

            `LANE ${lane.laneNumber} — ` +

            (nextKart
                ? `Next kart #${nextKart.kartNumber}`
                : "Empty");

        button.addEventListener("click", async () => {

            const pending = pendingPitRequest;

            pendingPitRequest = null;

            closeDialog("pitDialog");

            if (!pending) {
                return;
            }

            await executeCommand(async () => {

                requireMatchingContext(pending.request);

                const currentLane =
                    lastDashboardSnapshot.pitState?.pitLanes
                        ?.find(item =>
                            item.laneNumber === lane.laneNumber
                        );

                if (
                    currentLane?.karts[0]?.kartNumber !==
                    nextKart?.kartNumber
                ) {

                    throw new Error(
                        "The pit queue changed. Press PIT again."
                    );
                }

                await performPitStop({

                    ...pending.request,

                    laneNumber: lane.laneNumber
                });
            });
        });

        options.append(button);
    }

    $("pitDialog").showModal();
}

async function performPitStop(pitRequest) {

    requireMatchingContext(pitRequest);

    if (!isPitActionAvailable(lastDashboardSnapshot)) {

        throw new Error("Pit stop data is unavailable.");
    }

    await request("/api/live/pits/stop", {

        method: "POST",

        body: JSON.stringify(pitRequest)
    });

    pendingPitRequest = null;

    lastDashboardSnapshot = null;
}

function isPitActionAvailable(snapshot) {

    if (
        !snapshot?.configuration?.configured ||
        !snapshot?.pitState?.dataAvailable ||
        !hasFreshRaceData(true)
    ) {
        return false;
    }

    const status =
        snapshot.raceSnapshot?.sessionStatus;

    return ![
        "FINISHED",
        "WAITING",
        "PAUSED"
    ].includes(status);
}


// ======================================================
// PIT TIMER
// ======================================================

function renderPitTimer(timer) {

    $("pitTimerPanel").hidden = !timer?.visible;

    if (!timer?.visible) {
        return;
    }

    $("pitTimerValue").textContent =

        (timer.estimated && timer.elapsedMillis != null
            ? "~"
            : "") +

        formatLapTime(timer.elapsedMillis);

    $("pitTimerMinimum").textContent =
        formatLapTime(timer.minimumMillis);

    const internal = timer.internalElapsedMillis;

    const official = timer.elapsedMillis;

    const comparable =
        timer.completed === true &&
        Number.isFinite(internal) &&
        internal >= 0 &&
        Number.isFinite(official) &&
        official > 0;

    $("pitTimerOfficialLabel").hidden =
        !(timer.completed && Number.isFinite(official));

    $("pitTimerComparison").hidden =
        !comparable;

    $("pitTimerInternal").textContent = comparable

        ? (timer.internalEstimated ? "~" : "") +
            formatLapTime(internal)

        : "—";

    const difference =
        comparable ? internal - official : 0;

    $("pitTimerDifference").textContent = comparable

        ? (difference >= 0 ? "+" : "") +
            (difference / 1000).toFixed(3) + " s"

        : "—";

    let tone = "neutral";

    let message = formatStatus(timer.status);

    const recovered =
        timer.completed === true &&
        timer.elapsedMillis == null &&
        timer.status === "DATA_UNAVAILABLE";

    switch (timer.status) {

        case "BELOW_MINIMUM":
        case "ESTIMATED":

            tone = "warning";
            break;

        case "COMPLETED_INVALID":

            tone = "danger";
            break;

        case "MINIMUM_REACHED":
        case "COMPLETED_VALID":

            tone = "success";
            break;

        case "DATA_UNAVAILABLE":

            message = "Timing data unavailable";
            break;
    }

    if (timer.status === "ESTIMATED") {

        message =
            "Estimated timer start. Minimum not verified.";
    }

    if (recovered) {

        tone = "warning";

        message =
            "PIT RECOVERED — UNVERIFIED. " +
            "Unknown pit time. Minimum not verified.";
    }

    setTone($("pitTimerValue"), tone);

    $("pitTimerStatus").textContent = message;

    setProgress(
        $("pitTimerProgress"),
        timer.elapsedMillis,
        timer.minimumMillis,
        tone
    );
}


// ======================================================
// STINT MONITOR
// ======================================================

function renderStint(stint) {

    $("stintMonitorPanel").hidden = !stint?.visible;

    if (!stint?.visible) {
        return;
    }

    $("stintNumberLabel").textContent =

        stint.stintNumber == null
            ? "CURRENT STINT"
            : `TRACKED STINT #${stint.stintNumber}`;

    $("stintElapsed").textContent =

        (stint.estimated && stint.elapsedMillis != null
            ? "~"
            : "") +

        formatRaceTime(stint.elapsedMillis);

    $("stintMinimum").textContent =
        formatRaceTime(stint.minimumMillis);

    $("stintMaximum").textContent =
        formatRaceTime(stint.maximumMillis);

    let tone = "neutral";

    switch (stint.status) {

        case "MAXIMUM_REACHED":
        case "MAXIMUM_EXCEEDED":

            tone = "danger";
            break;

        case "TWO_MINUTES_REMAINING":
        case "ONE_MINUTE_REMAINING":
        case "UNKNOWN_START":

            tone = "warning";
            break;

        case "WITHIN_LIMITS":

            tone = "success";
            break;
    }

    setTone($("stintElapsed"), tone);

    $("stintMonitorStatus").textContent =

        stint.status === "UNKNOWN_START"
            ? "Unknown stint start. Set elapsed time manually."
            : formatStatus(stint.status);

    setProgress(
        $("stintProgress"),
        stint.elapsedMillis,
        stint.maximumMillis ?? stint.minimumMillis,
        tone
    );

    $("setStintStartButton").disabled =
        commandPending || !canSetStintStart();
}

function canSetStintStart() {

    const snapshot = lastDashboardSnapshot;

    const stint = snapshot?.stintStatus;

    const team = snapshot?.myTeam;

    return Boolean(

        hasFreshRaceData() &&

        team?.selected &&

        team?.available &&

        stint?.visible &&

        stint?.dataAvailable &&

        ![
            "IN_PIT",
            "PAUSED",
            "FINISHED",
            "DATA_UNAVAILABLE",
            "HIDDEN"
        ].includes(stint.status) &&

        ![
            "WAITING",
            "PAUSED",
            "FINISHED"
        ].includes(snapshot.raceSnapshot?.sessionStatus)
    );
}

function openStintStart() {

    if (!canSetStintStart()) {

        showError("Fresh timing data is required.");
        return;
    }

    const team = lastDashboardSnapshot.myTeam;

    if (!team?.selected) {
        return;
    }

    stintStartContext = {

        ...getRaceContext(lastDashboardSnapshot),

        participantId: team.participantId
    };

    $("stintMinutesInput").value = 0;

    $("stintSecondsInput").value = 0;

    clearLocalError("stintStartError");

    $("stintStartDialog").showModal();
}

async function saveStintStart(event) {

    event.preventDefault();

    const minutes = Number(
        $("stintMinutesInput").value
    );

    const seconds = Number(
        $("stintSecondsInput").value
    );

    await executeCommand(async () => {

        requireMatchingContext(stintStartContext);

        if (!canSetStintStart()) {

            throw new Error(
                "Stint data is unavailable."
            );
        }

        if (
            lastDashboardSnapshot.myTeam?.participantId !==
            stintStartContext.participantId
        ) {

            throw new Error("Selected team changed.");
        }

        if (
            !Number.isInteger(minutes) ||
            !Number.isInteger(seconds) ||
            minutes < 0 ||
            seconds < 0 ||
            seconds > 59
        ) {

            throw new Error("Invalid stint time.");
        }

        if (minutes * 60 + seconds > 86400) {

            throw new Error(
                "Maximum manual stint time is 24 hours."
            );
        }

        await request("/api/live/my-team/stint/start", {

            method: "POST",

            body: JSON.stringify({

                ...stintStartContext,

                elapsedSeconds: minutes * 60 + seconds
            })
        });

        seenWarningIds.clear();

        closeDialog("stintStartDialog");

    }, "stintStartError");
}


// ======================================================
// STINT WARNINGS
// ======================================================

function renderWarnings(snapshot) {

    const team = snapshot.myTeam;

    const stint = snapshot.stintStatus;

    const notice = $("stintWarningNotice");

    const context = JSON.stringify({

        generation: snapshot.connectionGeneration,

        sessionId: snapshot.raceSnapshot?.sessionId,

        participantId: team?.participantId,

        stintKey: stint?.stintKey
    });

    if (context !== warningContext) {

        warningContext = context;

        seenWarningIds.clear();

        notice.hidden = true;
    }

    if (
        !team?.selected ||
        !stint?.dataAvailable ||
        !hasFreshRaceData()
    ) {

        notice.hidden = true;

        return;
    }

    const warnings = snapshot.stintWarnings || [];

    if (warnings.length === 0) {

        notice.hidden = true;

        return;
    }

    const latest = warnings[warnings.length - 1];

    warnings.forEach(warning => {

        seenWarningIds.add(warning.warningId);
    });

    const message =
        `${latest.teamName || "My Team"} — ${latest.message}`;

    if (
        notice.textContent !== message ||
        notice.hidden
    ) {

        notice.textContent = message;

        notice.hidden = false;
    }
}


// ======================================================
// PIT STOP COUNTER
// ======================================================

function renderPitCounter(counter) {

    $("pitCounterPanel").hidden = !counter?.visible;

    if (!counter?.visible) {
        return;
    }

    $("pitCounterCompleted").textContent =

        `${counter.validPitStops} / ` +
        `${counter.requiredPitStops}`;

    $("pitCounterRemaining").textContent =

        counter.requirementCompleted
            ? "Tracked requirement completed"
            : `${counter.remainingPitStops} tracked stops remaining`;

    $("pitCounterDetails").textContent =

        `Invalid: ${counter.invalidPitStops} · ` +

        `Unverified: ${counter.unverifiedPitStops} · ` +

        `Active: ${counter.activePitStops}` +

        (counter.dataAvailable
            ? ""
            : " · Timing unavailable");

    setTone(

        $("pitCounterCompleted"),

        counter.requirementCompleted
            ? "success"
            : "neutral"
    );

    setProgress(

        $("pitCounterProgress"),

        counter.validPitStops,

        counter.requiredPitStops,

        "success"
    );
}


// ======================================================
// DATA FRESHNESS
// ======================================================

function hasFreshRaceData(forPitAction = false) {

    const snapshot = lastDashboardSnapshot;

    if (
        !socketConnected ||
        !snapshot?.raceSnapshot ||

        snapshot.operatingMode !== "LIVE" ||

        snapshot.connectionInfo?.status !==
        "CONNECTED" ||

        Date.now() - lastDashboardReceivedAt >
        MAX_DASHBOARD_AGE
    ) {
        return false;
    }

    const race = snapshot.raceSnapshot;

    if (
        !race.providerType ||

        race.providerType !==
        snapshot.connectionInfo?.providerType ||

        !Array.isArray(race.entries) ||

        race.entries.length === 0
    ) {
        return false;
    }

    const timestamp =
        parseTimestamp(race.receivedAt);

    if (!Number.isFinite(timestamp)) {
        return false;
    }

    // Snapshot age alone must not block race actions.
    // Provider health is maintained by the backend.

    return true;
}

function updateDataAge() {

    const snapshot = lastDashboardSnapshot;

    const element = $("liveDataStatus");

    const timestamp = parseTimestamp(

        snapshot?.raceSnapshot?.receivedAt ||

        snapshot?.connectionInfo?.lastUpdateAt
    );

    if (!Number.isFinite(timestamp)) {

        $("lastUpdate").textContent = "—";

    } else {

        const age = Math.max(
            0,
            Math.floor((Date.now() - timestamp) / 1000)
        );

        $("lastUpdate").textContent = `${age}s ago`;
    }

    if (!socketConnected) {

        element.textContent = "Dashboard disconnected";

        element.className = "danger-text";

    } else if (
        snapshot?.connectionInfo?.status === "RECONNECTING"
    ) {

        element.textContent =
            "RECONNECTING — Waiting for race data";

        element.className = "warning-text";

    } else if (
        snapshot?.connectionInfo?.status === "STALE" &&
        snapshot.connectionInfo.providerType === "PIXELCOM"
    ) {

        element.textContent =

            /session identity|session.*uncertain/i.test(
                snapshot.connectionInfo.message || ""
            )

                ? "SESSION IDENTITY UNCERTAIN"

                : "DATA STALE — Waiting for reliable race data";

        element.className = "warning-text";

    } else if (!snapshot?.raceSnapshot) {

        element.textContent = "Waiting for race data";

        element.className = "muted-text";

    } else if (!hasFreshRaceData()) {

        element.textContent = "DATA STALE";

        element.className = "warning-text";

    } else {

        element.textContent = "LIVE DATA";

        element.className = "success-text";
    }

    if (!hasFreshRaceData()) {

        $("stintWarningNotice").hidden = true;

        if (!$("stintMonitorPanel").hidden) {

            $("stintMonitorStatus").textContent =
                "Timing data unavailable or stale";
        }

        if (!$("pitTimerPanel").hidden) {

            $("pitTimerStatus").textContent =
                "Timing data unavailable or stale";
        }

        stintStartContext = null;

        closeDialog("stintStartDialog");
    }

    if (!isPitActionAvailable(snapshot)) {

        cancelPendingPit();
    }

    if (
        snapshot?.raceSnapshot &&
        snapshot.connectionInfo?.status === "CONNECTED"
    ) {

        renderTimingTable(snapshot);
    }

    updateControls();
}

function parseTimestamp(value) {

    if (typeof value === "number") {

        return value < 1000000000000
            ? value * 1000
            : value;
    }

    return typeof value === "string"
        ? Date.parse(value)
        : NaN;
}

function getRaceContext(snapshot) {

    if (!snapshot?.raceSnapshot) {
        return null;
    }

    return {

        connectionGeneration:
        snapshot.connectionGeneration,

        sessionId:
            snapshot.raceSnapshot.sessionId ?? null,

        sessionName:
            snapshot.raceSnapshot.sessionName ?? null
    };
}

function sameContext(first, second) {

    return first != null &&
        second != null &&

        first.connectionGeneration ===
        second.connectionGeneration &&

        first.sessionId === second.sessionId &&

        first.sessionName === second.sessionName;
}

function requireMatchingContext(context) {

    const current =
        getRaceContext(lastDashboardSnapshot);

    if (
        !hasFreshRaceData() ||
        !sameContext(context, current)
    ) {

        throw new Error(
            "Live connection or race session changed. Retry."
        );
    }
}

function invalidateRaceUi() {

    pendingPitRequest = null;

    stintStartContext = null;

    configurationContext = null;

    warningContext = null;

    seenWarningIds.clear();

    timingSignature = "";

    pitSignature = "";

    [
        "configurationDialog",
        "pitDialog",
        "minimumStintWarningDialog",
        "stintStartDialog"
    ].forEach(closeDialog);

    $("stintWarningNotice").hidden = true;
}

function clearRaceData() {

    $("sessionName").textContent =
        "Waiting for race data";

    [
        "sessionType",
        "liveElapsedTime",
        "liveRemainingTime",
        "liveSessionStatus",
        "participantCount"
    ].forEach(id => {

        $(id).textContent = "—";
    });

    timingSignature = "";

    showEmptyTiming("No live race data available.");
}

function clearDashboard() {

    clearRaceData();

    renderConfiguration(null);

    renderMyTeam(null);

    renderPitLanes(null);

    renderPitTimer(null);

    renderStint(null);

    renderPitCounter(null);
}


// ======================================================
// UI CONTROLS
// ======================================================

function updateControls() {

    const snapshot = lastDashboardSnapshot;

    const status = snapshot?.connectionInfo?.status;

    const busy = commandPending || pageLeaving;

    $("connectButton").disabled =

        busy ||
        !socketConnected ||

        [
            "CONNECTING",
            "RECONNECTING"
        ].includes(status);

    $("disconnectButton").disabled =

        busy ||
        !socketConnected ||
        !status ||
        status === "DISCONNECTED";

    $("simulationModeButton").disabled = busy;

    $("configurationButton").disabled =

        busy ||
        (!socketConnected && !preparationState);

    $("changeMyTeamButton").disabled =

        busy || !socketConnected;

    if (
        snapshot?.raceSnapshot &&
        snapshot.connectionInfo?.status === "CONNECTED"
    ) {

        renderTimingTable(snapshot);

    } else {

        document.querySelectorAll(
            ".pit-button, .select-team-button, .my-team-button"
        ).forEach(button => {

            button.disabled = true;
        });
    }

    $("setStintStartButton").disabled =
        busy || !canSetStintStart();
}

function setTone(element, tone) {

    element.classList.remove(
        "success-text",
        "warning-text",
        "danger-text"
    );

    if (tone !== "neutral") {

        element.classList.add(`${tone}-text`);
    }
}

function setProgress(element, value, maximum, tone) {

    let percentage = 0;

    if (value != null && maximum != null) {

        percentage = maximum === 0
            ? 100
            : Math.max(
                0,
                Math.min(100, value / maximum * 100)
            );
    }

    element.style.width = `${percentage}%`;

    element.classList.toggle(
        "warning", tone === "warning"
    );

    element.classList.toggle(
        "danger", tone === "danger"
    );
}

function closeDialog(id) {

    const dialog = $(id);

    if (dialog.open) {
        dialog.close();
    }
}

function showError(message) {

    showLocalError("liveErrorMessage", message);
}

function showLocalError(id, message) {

    const element = $(id);

    element.textContent = message;

    element.hidden = false;
}

function clearLocalError(id) {

    $(id).textContent = "";

    $(id).hidden = true;
}

async function executeCommand(
    action,
    errorId = "liveErrorMessage"
) {

    if (commandPending) {
        return;
    }

    commandPending = true;

    preparationRevision++;

    clearLocalError(errorId);

    updateControls();

    try {

        await action();

    } catch (error) {

        showLocalError(errorId, error.message);

    } finally {

        commandPending = false;

        timingSignature = "";

        updateControls();
    }
}


// ======================================================
// TIME FORMATTING
// ======================================================

function formatLapTime(milliseconds) {

    if (
        milliseconds == null ||
        !Number.isFinite(milliseconds) ||
        milliseconds < 0
    ) {
        return "—";
    }

    const time = Math.round(milliseconds);

    const minutes = Math.floor(time / 60000);

    const seconds = Math.floor(
        (time % 60000) / 1000
    );

    const fraction = String(time % 1000)
        .padStart(3, "0");

    if (minutes > 0) {

        return `${minutes}:` +
            `${String(seconds).padStart(2, "0")}.` +
            fraction;
    }

    return `${seconds}.${fraction}`;
}

function formatRaceTime(milliseconds) {

    if (
        milliseconds == null ||
        !Number.isFinite(milliseconds) ||
        milliseconds < 0
    ) {
        return "—";
    }

    const total = Math.floor(milliseconds / 1000);

    const hours = Math.floor(total / 3600);

    const minutes = Math.floor(
        (total % 3600) / 60
    );

    const seconds = total % 60;

    const parts = [

        String(minutes).padStart(2, "0"),

        String(seconds).padStart(2, "0")
    ];

    if (hours > 0) {

        parts.unshift(
            String(hours).padStart(2, "0")
        );
    }

    return parts.join(":");
}

function formatGap(gap) {

    if (!gap) {
        return "—";
    }

    if (gap.displayText != null) {

        return gap.displayText;
    }

    if (gap.laps != null) {

        return `+${gap.laps}L`;
    }

    if (gap.milliseconds != null) {

        return `+${formatLapTime(gap.milliseconds)}`;
    }

    return "—";
}

function formatStatus(status) {

    return status == null
        ? "—"
        : String(status).replaceAll("_", " ");
}


// ======================================================
// HTTP REQUESTS
// ======================================================

async function request(url, options = {}) {

    const controller = new AbortController();

    const timeout = setTimeout(

        () => controller.abort(),

        15000
    );

    try {

        const response = await fetch(url, {

            ...options,

            cache: "no-store",

            signal: controller.signal,

            headers: {

                "Content-Type": "application/json",

                ...options.headers
            }
        });

        const text = await response.text();

        let data = null;

        if (text) {

            try {

                data = JSON.parse(text);

            } catch (error) {

                data = text;
            }
        }

        if (!response.ok) {

            throw new Error(

                data?.detail ||
                data?.message ||
                `Request failed (${response.status})`
            );
        }

        return data;

    } catch (error) {

        if (error.name === "AbortError") {

            throw new Error(
                "Server request timed out."
            );
        }

        throw error;

    } finally {

        clearTimeout(timeout);
    }
}

initialize();