"use strict";

const $ = id => document.getElementById(id);

const elapsedTime = $("elapsedTime");
const remainingTime = $("remainingTime");
const raceStatus = $("raceStatus");
const connectionStatus = $("connectionStatus");

const startButton = $("startButton");
const pauseButton = $("pauseButton");
const resumeButton = $("resumeButton");
const resetButton = $("resetButton");
const configurationButton = $("configurationButton");

const speedButtons = document.querySelectorAll(".speed-button");

const timingBody = $("timingBody");
const myTeamColumn = $("myTeamColumn");
const changeMyTeamButton = $("changeMyTeamButton");

const pitLanesContainer = $("pitLanes");
const configurationStatus = $("configurationStatus");
const errorMessage = $("errorMessage");

const configurationDialog = $("configurationDialog");
const configurationForm = $("configurationForm");
const configurationError = $("configurationError");
const saveConfigurationButton = $("saveConfigurationButton");

const laneCountInput = $("laneCountInput");
const minStintInput = $("minStintInput");
const maxStintInput = $("maxStintInput");
const minPitInput = $("minPitInput");
const minimumPitStopsInput = $("minimumPitStopsInput");

const manualKartInputs = $("manualKartInputs");
const automaticHint = $("automaticHint");

const pitDialog = $("pitDialog");
const pitDialogTeam = $("pitDialogTeam");
const pitDialogError = $("pitDialogError");
const pitLaneOptions = $("pitLaneOptions");

const minimumStintWarningDialog =
    $("minimumStintWarningDialog");

const continuePitButton = $("continuePitButton");

let socket = null;

let connected = false;
let commandPending = false;
let changingMyTeam = false;
let configurationPromptShown = false;

let snapshot = null;
let pendingPitTeamId = null;

let pendingWarning = null;

let lastTableSignature = "";
let lastPitLanesSignature = "";
let lastPitOptionsSignature = "";

const displayedWarningIds = new Set();

let activeWarningId = null;
let activeWarningContext = null;


/* =========================
   WEBSOCKET
   ========================= */

function connectWebSocket() {

    const protocol =
        window.location.protocol === "https:"
            ? "wss:"
            : "ws:";

    socket = new WebSocket(
        `${protocol}//${window.location.host}/ws/timing`
    );

    socket.onopen = () => {

        connected = true;

        connectionStatus.textContent = "CONNECTED";
        connectionStatus.className = "connected";

        errorMessage.textContent = "";

        updateButtons();
    };

    socket.onmessage = event => {

        try {

            const previousConfiguration =
                snapshot?.configuration;

            snapshot = JSON.parse(event.data);

            if (
                previousConfiguration &&
                !snapshot.configuration
            ) {

                configurationPromptShown = false;
                changingMyTeam = false;

                clearStintWarnings();
                closeMinimumStintWarning();
            }

            renderDashboard();

            if (
                !snapshot.configuration &&
                snapshot.race.status === "NOT_STARTED" &&
                !configurationPromptShown &&
                !configurationDialog.open &&
                !commandPending
            ) {

                configurationPromptShown = true;

                openConfigurationDialog();
            }

        } catch (error) {

            console.error(error);

            errorMessage.textContent =
                "Unable to process timing data.";
        }
    };

    socket.onclose = () => {

        connected = false;

        connectionStatus.textContent = "DISCONNECTED";
        connectionStatus.className = "disconnected";

        closePitDialog();
        closeMinimumStintWarning();

        renderDashboard();

        setTimeout(connectWebSocket, 2000);
    };

    socket.onerror = () => {

        socket.close();
    };
}


/* =========================
   MAIN DASHBOARD
   ========================= */

function renderDashboard() {

    if (!snapshot) {

        updateButtons();

        return;
    }

    updateRaceInfo();
    updateSpeedButtons();
    updateConfigurationStatus();
    updateTimingTable();
    updatePitLanes();
    updateStintMonitor();
    updatePitTimer();
    updateMinimumStintWarning();
    updateButtons();

    if (pitDialog.open) {

        const team = getTeam(pendingPitTeamId);

        if (
            !team ||
            team.status === "IN_PIT" ||
            snapshot.race.status !== "RUNNING"
        ) {

            if (!commandPending) {

                closePitDialog();
            }

        } else {

            renderPitLaneOptions();
        }
    }
}


function updateRaceInfo() {

    const race = snapshot.race;

    elapsedTime.textContent =
        formatRaceTime(race.elapsedTimeMillis);

    remainingTime.textContent =
        formatRaceTime(race.remainingTimeMillis);

    raceStatus.textContent = race.status;
}


function updateConfigurationStatus() {

    const config = snapshot.configuration;

    if (!config) {

        configurationStatus.textContent =
            "Race configuration required";

        return;
    }

    configurationStatus.textContent =

        `${config.pitLaneCount} Pit Lane(s)` +

        ` | Minimum Pit Time: ${config.minPitSeconds}s` +

        ` | Min Stint: ${config.minStintMinutes ?? "—"}` +

        ` | Max Stint: ${config.maxStintMinutes ?? "—"}`;
}


function updateSpeedButtons() {

    speedButtons.forEach(button => {

        const active =
            Number(button.dataset.speed) ===
            snapshot.simulationSpeed;

        button.classList.toggle("active", active);

        button.setAttribute(
            "aria-pressed",
            String(active)
        );
    });
}


function updateButtons() {

    const locked =
        !connected || !snapshot || commandPending;

    const status = snapshot?.race.status;

    const configured =
        Boolean(snapshot?.configuration);

    startButton.disabled =
        locked ||
        !configured ||
        status !== "NOT_STARTED";

    pauseButton.disabled =
        locked || status !== "RUNNING";

    resumeButton.disabled =
        locked || status !== "PAUSED";

    resetButton.disabled =
        locked ||
        (status === "NOT_STARTED" && !configured);

    configurationButton.disabled =
        locked || status !== "NOT_STARTED";

    changeMyTeamButton.disabled = locked;

    saveConfigurationButton.disabled = locked;

    continuePitButton.disabled =
        locked || status !== "RUNNING";

    speedButtons.forEach(button => {

        button.disabled = locked;
    });
}


/* =========================
   LIVE TIMING TABLE
   ========================= */

function updateTimingTable() {

    const standings = snapshot.standings || [];

    const teams = snapshot.race.teams || [];

    const selectedTeamId =
        snapshot.myTeam?.selected
            ? snapshot.myTeam.teamId
            : null;

    const showSelection =
        selectedTeamId === null || changingMyTeam;

    myTeamColumn.hidden = !showSelection;

    changeMyTeamButton.hidden =
        selectedTeamId === null;

    changeMyTeamButton.textContent =
        changingMyTeam
            ? "Cancel Selection"
            : "Change My Team";

    const signature = JSON.stringify({

        standings,
        teams,
        selectedTeamId,
        showSelection,
        connected,
        commandPending,
        status: snapshot.race.status,
        configured: Boolean(snapshot.configuration)
    });

    if (signature === lastTableSignature) {

        return;
    }

    lastTableSignature = signature;

    const bestLaps = standings

        .map(row => row.bestLapMillis)

        .filter(time =>
            time !== null && time !== undefined
        );

    const fastestLap =

        bestLaps.length > 0

            ? Math.min(...bestLaps)

            : null;

    const fragment =
        document.createDocumentFragment();

    standings.forEach(row => {

        const team = teams.find(
            item => item.id === row.teamId
        );

        const isMyTeam =
            row.teamId === selectedTeamId;

        const tr = document.createElement("tr");

        tr.dataset.teamId = row.teamId;

        if (isMyTeam) {

            tr.classList.add("my-team-row");
        }

        appendCell(tr, row.position);

        const nameCell = appendCell(

            tr,

            `${isMyTeam ? "★ " : ""}${row.teamName}`
        );

        if (isMyTeam) {

            nameCell.classList.add("my-team-name");
        }

        appendCell(tr, row.kartNumber);
        appendCell(tr, row.totalLaps);

        appendCell(
            tr,
            formatLapTime(row.lastLapMillis)
        );

        const bestCell = appendCell(
            tr,
            formatLapTime(row.bestLapMillis)
        );

        if (
            fastestLap !== null &&
            row.bestLapMillis === fastestLap
        ) {

            bestCell.classList.add("fastest-lap");
        }

        appendCell(

            tr,

            formatGap(
                row.gapMillis,
                row.gapLaps,
                row.position === 1
            )
        );

        appendCell(

            tr,

            formatGap(
                row.intervalMillis,
                row.intervalLaps,
                row.position === 1
            )
        );

        /* PIT COLUMN */

        const pitCell =
            document.createElement("td");

        if (team?.status === "IN_PIT") {

            const label =
                document.createElement("span");

            label.className = "in-pit-label";

            label.textContent = "IN PIT";

            pitCell.appendChild(label);

        } else {

            const button =
                document.createElement("button");

            button.className = "pit-button";

            button.textContent = "PIT";

            button.disabled =
                !connected ||
                commandPending ||
                !snapshot.configuration ||
                snapshot.race.status !== "RUNNING";

            button.setAttribute(
                "aria-label",
                `Pit stop for ${row.teamName}`
            );

            button.addEventListener("click", () => {

                handlePitClick(row.teamId);
            });

            pitCell.appendChild(button);
        }

        tr.appendChild(pitCell);

        /* MY TEAM COLUMN */

        if (showSelection) {

            const selectionCell =
                document.createElement("td");

            const button =
                document.createElement("button");

            button.className = "select-team-button";

            button.textContent =
                isMyTeam ? "SELECTED" : "SELECT";

            button.disabled =
                !connected || commandPending;

            button.setAttribute(
                "aria-label",
                `Select ${row.teamName} as My Team`
            );

            button.addEventListener("click", () => {

                selectMyTeam(row.teamId);
            });

            selectionCell.appendChild(button);

            tr.appendChild(selectionCell);
        }

        fragment.appendChild(tr);
    });

    const focused = document.activeElement;
    const focusedRow = focused?.closest("tr");

    const focusedTeamId =
        focusedRow?.dataset.teamId;

    const focusedClass =

        focused?.classList.contains("pit-button")

            ? ".pit-button"

            : focused?.classList.contains("select-team-button")

                ? ".select-team-button"

                : null;

    timingBody.replaceChildren(fragment);

    if (focusedTeamId && focusedClass) {

        const replacement =
            timingBody.querySelector(
                `tr[data-team-id="${focusedTeamId}"] ${focusedClass}`
            );

        if (replacement && !replacement.disabled) {

            replacement.focus({ preventScroll: true });
        }
    }
}


function appendCell(row, value) {

    const cell = document.createElement("td");

    cell.textContent = value ?? "—";

    row.appendChild(cell);

    return cell;
}


/* =========================
   PIT LANES
   ========================= */

function updatePitLanes() {

    const lanes = snapshot.pitLanes || [];

    const signature = JSON.stringify(lanes);

    if (signature === lastPitLanesSignature) {

        return;
    }

    lastPitLanesSignature = signature;

    $("pitLaneCount").textContent =
        `${lanes.length} ${lanes.length === 1 ? "Lane" : "Lanes"}`;

    pitLanesContainer.replaceChildren();

    if (lanes.length === 0) {

        const message =
            document.createElement("p");

        message.className = "empty-message";

        message.textContent =
            "Configure the race to initialize pit lanes.";

        pitLanesContainer.appendChild(message);

        return;
    }

    lanes.forEach(lane => {

        const laneElement =
            document.createElement("article");

        laneElement.className = "pit-lane";

        const title =
            document.createElement("h3");

        title.textContent =
            `LANE ${lane.laneNumber}`;

        laneElement.appendChild(title);

        laneElement.appendChild(
            createLaneDirection("↑ EXIT")
        );

        lane.karts.forEach((kart, index) => {

            const kartElement =
                document.createElement("div");

            kartElement.className = "pit-kart";

            if (index === 0) {

                kartElement.classList.add("next-kart");
            }

            const number =
                document.createElement("div");

            number.className = "pit-kart-number";

            number.textContent =
                `#${kart.kartNumber}`;

            kartElement.appendChild(number);

            kartElement.appendChild(
                createKartStat(
                    "BEST",
                    kart.bestLapMillis,
                    true
                )
            );

            kartElement.appendChild(
                createKartStat(
                    "AVG",
                    kart.averageLapMillis,
                    false
                )
            );

            if (index === 0) {

                const next =
                    document.createElement("div");

                next.className = "next-kart-label";

                next.textContent = "NEXT KART";

                kartElement.appendChild(next);
            }

            laneElement.appendChild(kartElement);
        });

        if (lane.karts.length === 0) {

            const message =
                document.createElement("p");

            message.className = "empty-message";

            message.textContent = "No karts";

            laneElement.appendChild(message);
        }

        laneElement.appendChild(
            createLaneDirection("↑ ENTRY")
        );

        pitLanesContainer.appendChild(laneElement);
    });
}


function createLaneDirection(text) {

    const element = document.createElement("div");

    element.className = "lane-direction";

    element.textContent = text;

    return element;
}


function createKartStat(label, time, best) {

    const container =
        document.createElement("div");

    container.className = "kart-stat";

    const labelElement =
        document.createElement("span");

    labelElement.className = "kart-stat-label";

    labelElement.textContent = label;

    const valueElement =
        document.createElement("span");

    valueElement.className =

        best

            ? "kart-stat-value best"

            : "kart-stat-value";

    valueElement.textContent =
        formatLapTime(time);

    container.append(
        labelElement,
        valueElement
    );

    return container;
}


/* =========================
   PIT STOP COMMANDS
   ========================= */

async function handlePitClick(teamId) {

    if (
        commandPending ||
        !connected ||
        !snapshot?.configuration ||
        snapshot.race.status !== "RUNNING"
    ) {

        return;
    }

    const team = getTeam(teamId);

    if (!team || team.status === "IN_PIT") {

        return;
    }

    if (snapshot.configuration.minStintMinutes == null) {

        proceedToPit(teamId);

        return;
    }

    commandPending = true;

    errorMessage.textContent = "";

    renderDashboard();

    let warning = null;

    try {

        warning = await request(
            `/api/pits/warning/${teamId}`
        );

    } catch (error) {

        errorMessage.textContent = error.message;

    } finally {

        commandPending = false;

        renderDashboard();
    }

    if (
        !warning ||
        !connected ||
        snapshot.race.status !== "RUNNING" ||
        getTeam(teamId)?.status !== "ON_TRACK"
    ) {

        return;
    }

    if (warning.warningRequired) {

        openMinimumStintWarning(warning);

    } else {

        proceedToPit(teamId);
    }
}


function proceedToPit(teamId) {

    if (
        commandPending ||
        !connected ||
        snapshot.race.status !== "RUNNING"
    ) {

        return;
    }

    const team = getTeam(teamId);

    if (!team || team.status === "IN_PIT") {

        return;
    }

    const lanes = snapshot.pitLanes || [];

    if (lanes.length === 0) {

        errorMessage.textContent =
            "No pit lanes available.";

        return;
    }

    if (lanes.length === 1) {

        performPitStop(
            teamId,
            lanes[0].laneNumber
        );

        return;
    }

    pendingPitTeamId = teamId;

    pitDialogError.textContent = "";

    lastPitOptionsSignature = "";

    renderPitLaneOptions();

    pitDialog.showModal();
}


function renderPitLaneOptions() {

    const team = getTeam(pendingPitTeamId);

    if (!team) {

        return;
    }

    pitDialogTeam.textContent =
        `${team.name} — Incoming kart #${team.kartNumber}`;

    const lanes = snapshot.pitLanes || [];

    const signature = JSON.stringify({

        lanes,
        commandPending,
        connected
    });

    if (signature === lastPitOptionsSignature) {

        return;
    }

    lastPitOptionsSignature = signature;

    pitLaneOptions.replaceChildren();

    lanes.forEach(lane => {

        const nextKart = lane.karts[0];

        const button =
            document.createElement("button");

        button.className = "lane-select-button";

        button.textContent =

            nextKart

                ? `LANE ${lane.laneNumber} — Next kart #${nextKart.kartNumber}`

                : `LANE ${lane.laneNumber} — EMPTY`;

        button.disabled =
            commandPending ||
            !connected ||
            !nextKart;

        button.addEventListener("click", () => {

            performPitStop(
                pendingPitTeamId,
                lane.laneNumber
            );
        });

        pitLaneOptions.appendChild(button);
    });
}


async function performPitStop(teamId, laneNumber) {

    if (commandPending || !connected) {

        return;
    }

    const team = getTeam(teamId);

    if (
        !team ||
        team.status === "IN_PIT" ||
        snapshot.race.status !== "RUNNING"
    ) {

        return;
    }

    commandPending = true;

    errorMessage.textContent = "";
    pitDialogError.textContent = "";

    renderDashboard();

    try {

        const pitStop = await request(

            `/api/pits/stop/${teamId}/${laneNumber}`,

            "POST"
        );

        const currentTeam = getTeam(teamId);

        if (
            currentTeam &&
            currentTeam.kartNumber ===
            pitStop.incomingKartNumber
        ) {

            currentTeam.kartNumber =
                pitStop.outgoingKartNumber;

            currentTeam.status = "IN_PIT";

            const row = snapshot.standings.find(
                item => item.teamId === teamId
            );

            if (row) {

                row.kartNumber =
                    pitStop.outgoingKartNumber;
            }
        }

        closePitDialog();

    } catch (error) {

        if (pitDialog.open) {

            pitDialogError.textContent =
                error.message;

        } else {

            errorMessage.textContent =
                error.message;
        }

    } finally {

        commandPending = false;

        renderDashboard();
    }
}


function closePitDialog() {

    if (pitDialog.open) {

        pitDialog.close();
    }

    pendingPitTeamId = null;

    lastPitOptionsSignature = "";
}


function getTeam(teamId) {

    return snapshot?.race.teams.find(
        team => team.id === teamId
    );
}


/* =========================
   MINIMUM STINT WARNING
   ========================= */

function openMinimumStintWarning(warning) {

    pendingWarning = {

        ...warning,

        checkedAtRaceMillis:
        snapshot.race.elapsedTimeMillis
    };

    updateMinimumStintWarning();

    if (
        pendingWarning &&
        !minimumStintWarningDialog.open
    ) {

        minimumStintWarningDialog.showModal();
    }
}


function updateMinimumStintWarning() {

    if (!pendingWarning || !snapshot) {

        return;
    }

    const team = getTeam(pendingWarning.teamId);

    if (
        !connected ||
        !team ||
        team.status === "IN_PIT" ||
        team.kartNumber !== pendingWarning.kartNumber ||
        !snapshot.configuration ||
        snapshot.race.status === "NOT_STARTED" ||
        snapshot.race.status === "FINISHED"
    ) {

        closeMinimumStintWarning();

        return;
    }

    let currentElapsed =
        pendingWarning.elapsedMillis +

        Math.max(
            0,

            snapshot.race.elapsedTimeMillis -
            pendingWarning.checkedAtRaceMillis
        );

    const liveStint = snapshot.stintStatus;

    if (
        liveStint?.visible &&
        liveStint.teamId === pendingWarning.teamId &&
        liveStint.stintNumber === pendingWarning.stintNumber
    ) {

        currentElapsed = liveStint.elapsedMillis;
    }

    const minimum =
        pendingWarning.minimumMillis;

    const remaining = Math.max(

        0,

        minimum - currentElapsed
    );

    $("warningTeam").textContent =

        `${pendingWarning.teamName} — ` +

        `Kart #${pendingWarning.kartNumber} | ` +

        `Stint ${pendingWarning.stintNumber}`;

    $("warningElapsed").textContent =
        formatStintTime(currentElapsed);

    $("warningMinimum").textContent =
        formatStintTime(minimum);

    $("warningRemaining").textContent =
        formatStintTime(remaining, true);

    const message =
        $("minimumStintWarningMessage");

    const minimumReached = remaining === 0;

    message.classList.toggle(
        "minimum-met",
        minimumReached
    );

    $("warningRemaining").style.color =

        minimumReached

            ? "var(--green)"

            : "var(--yellow)";

    message.textContent =

        minimumReached

            ? "Minimum stint time has now been reached."

            : "Minimum stint time has not been reached.";

    if (snapshot.race.status === "PAUSED") {

        message.textContent += " | PAUSED";
    }

    continuePitButton.textContent =
        "CONTINUE PIT";
}


function closeMinimumStintWarning() {

    pendingWarning = null;

    if (minimumStintWarningDialog.open) {

        minimumStintWarningDialog.close();
    }
}


$("cancelStintWarningButton").addEventListener(
    "click",
    () => {

        closeMinimumStintWarning();
    }
);


continuePitButton.addEventListener(
    "click",
    () => {

        if (
            !pendingWarning ||
            commandPending ||
            !connected ||
            snapshot.race.status !== "RUNNING"
        ) {

            return;
        }

        const teamId = pendingWarning.teamId;

        closeMinimumStintWarning();

        proceedToPit(teamId);
    }
);


minimumStintWarningDialog.addEventListener(
    "cancel",
    event => {

        event.preventDefault();

        closeMinimumStintWarning();
    }
);


/* =========================
   MY TEAM
   ========================= */

async function selectMyTeam(teamId) {

    if (commandPending || !connected) {

        return;
    }

    commandPending = true;

    errorMessage.textContent = "";

    renderDashboard();

    try {

        const selected = await request(

            `/api/my-team/select/${teamId}`,

            "POST"
        );

        snapshot.myTeam = selected;

        changingMyTeam = false;

        snapshot.pitTimer = {
            visible: false
        };

        snapshot.stintStatus = {
            visible: false
        };

        snapshot.pitStopCounter = {
            visible: false
        };

        snapshot.stintWarnings = [];

        activeWarningId = null;
        activeWarningContext = null;

        $("stintWarningNotice").hidden = true;

    } catch (error) {

        errorMessage.textContent = error.message;

    } finally {

        commandPending = false;

        renderDashboard();
    }
}


changeMyTeamButton.addEventListener("click", () => {

    changingMyTeam = !changingMyTeam;

    renderDashboard();
});


/* =========================
   STINT MONITOR
   ========================= */

function updateStintMonitor() {

    const panel = $("stintMonitorPanel");

    const myTeam = snapshot.myTeam;

    const stint = snapshot.stintStatus;

    const counter = snapshot.pitStopCounter;

    const stintVisible = Boolean(

        myTeam?.selected &&

        stint?.visible &&

        stint.teamId === myTeam.teamId
    );

    const counterVisible = Boolean(

        myTeam?.selected &&

        counter?.visible &&

        counter.teamId === myTeam.teamId
    );

    if (!stintVisible && !counterVisible) {

        panel.hidden = true;

        $("stintWarningNotice").hidden = true;

        return;
    }

    panel.hidden = false;

    panel.className = "stint-monitor-panel";

    const kartNumber = stintVisible

        ? stint.kartNumber

        : myTeam.kartNumber;

    $("stintMonitorTeam").textContent =

        `${myTeam.teamName} | Kart #${kartNumber}`;

    $("stintCurrentMetric").hidden =
        !stintVisible;

    $("stintMinimumMetric").hidden =

        !stintVisible ||

        stint.minimumMillis == null;

    $("stintMaximumMetric").hidden =

        !stintVisible ||

        stint.maximumMillis == null;

    $("pitCounterMetric").hidden =
        !counterVisible;

    let statusText = "";

    if (stintVisible) {

        $("stintNumberLabel").textContent =
            `CURRENT STINT ${stint.stintNumber}`;

        $("stintElapsed").textContent =
            formatStintTime(stint.elapsedMillis);

        $("stintMinimum").textContent =
            formatStintTime(stint.minimumMillis);

        $("stintMaximum").textContent =
            formatStintTime(stint.maximumMillis);

        const progressLimit =

            stint.maximumMillis ??

            stint.minimumMillis;

        $("stintProgressTrack").hidden =
            !progressLimit;

        const percentage = progressLimit

            ? Math.min(
                100,
                stint.elapsedMillis /
                progressLimit * 100
            )

            : 0;

        $("stintProgress").style.width =

            `${Math.max(0, percentage)}%`;

        switch (stint.status) {

            case "NOT_STARTED":

                panel.classList.add("stint-neutral");

                statusText =
                    "Waiting for race start";

                break;

            case "BELOW_MINIMUM":

                panel.classList.add("stint-yellow");

                statusText =

                    "Minimum stint in " +

                    formatStintTime(
                        stint.remainingToMinimumMillis,
                        true
                    );

                break;

            case "WITHIN_LIMITS":

                statusText =
                    stint.minimumMillis != null

                        ? "Minimum stint completed"

                        : "Stint time OK";

                if (stint.maximumMillis != null) {

                    statusText +=

                        " | Maximum in " +

                        formatStintTime(
                            stint.remainingToMaximumMillis,
                            true
                        );
                }

                break;

            case "TWO_MINUTES_REMAINING":

                panel.classList.add("stint-yellow");

                statusText =

                    "Maximum stint in " +

                    formatStintTime(
                        stint.remainingToMaximumMillis,
                        true
                    );

                break;

            case "ONE_MINUTE_REMAINING":

                panel.classList.add("stint-orange");

                statusText =

                    "Maximum stint in " +

                    formatStintTime(
                        stint.remainingToMaximumMillis,
                        true
                    );

                break;

            case "MAXIMUM_REACHED":

                panel.classList.add("stint-red");

                statusText =
                    "MAXIMUM STINT REACHED";

                break;

            case "MAXIMUM_EXCEEDED":

                panel.classList.add("stint-red");

                statusText =

                    "MAXIMUM STINT EXCEEDED | +" +

                    formatStintTime(
                        stint.elapsedMillis -
                        stint.maximumMillis
                    );

                break;

            case "IN_PIT":

                panel.classList.add("stint-neutral");

                statusText =

                    "IN PIT — Waiting for next stint";

                break;

            case "FINISHED":

                panel.classList.add("stint-neutral");

                statusText = "RACE FINISHED";

                break;
        }

        if (
            !stint.minimumReached &&
            stint.minimumMillis != null &&
            (
                stint.status === "TWO_MINUTES_REMAINING" ||
                stint.status === "ONE_MINUTE_REMAINING"
            )
        ) {

            statusText +=

                " | Minimum not reached";
        }

    } else {

        $("stintProgressTrack").hidden = true;
    }

    if (counterVisible) {

        $("pitCounterRemaining").textContent =

            counter.remainingPitStops;

        $("pitCounterCompleted").textContent =

            `${counter.completedPitStops}/` +

            `${counter.requiredPitStops} completed`;

        $("pitCounterMetric").classList.toggle(

            "requirement-completed",

            counter.requirementCompleted
        );
    }

    if (!connected) {

        statusText +=
            (statusText ? " | " : "") + "CONNECTION LOST";

    } else if (snapshot.race.status === "PAUSED") {

        statusText +=
            (statusText ? " | " : "") + "PAUSED";
    }

    $("stintMonitorStatus").textContent =
        statusText;

    updateStintWarnings(stintVisible ? stint : null);
}


/* =========================
   MAXIMUM STINT WARNINGS
   ========================= */

function updateStintWarnings(stint) {

    const notice = $("stintWarningNotice");

    if (
        !connected ||
        !stint ||
        stint.inPit ||
        stint.maximumMillis == null ||
        snapshot.race.status === "NOT_STARTED" ||
        snapshot.race.status === "FINISHED"
    ) {

        notice.hidden = true;

        activeWarningId = null;
        activeWarningContext = null;

        return;
    }

    const context =

        `${stint.teamId}:` +

        `${stint.stintNumber}:` +

        `${stint.startRaceTimeMillis}`;

    if (context !== activeWarningContext) {

        activeWarningContext = context;

        activeWarningId = null;

        notice.hidden = true;
    }

    const warnings =

        (snapshot.stintWarnings || [])

            .filter(warning =>

                warning.teamId === stint.teamId &&

                warning.stintNumber === stint.stintNumber
            );

    if (warnings.length === 0) {

        notice.hidden = true;

        activeWarningId = null;

        return;
    }

    const priority = {

        TWO_MINUTES_REMAINING: 1,

        ONE_MINUTE_REMAINING: 2,

        MAXIMUM_REACHED: 3
    };

    const latestWarning = [...warnings].sort(

        (first, second) =>

            priority[second.warningType] -

            priority[first.warningType]

    )[0];

    const newWarning =
        !displayedWarningIds.has(
            latestWarning.warningId
        );

    warnings.forEach(warning => {

        displayedWarningIds.add(
            warning.warningId
        );
    });

    if (
        newWarning ||
        activeWarningId !== latestWarning.warningId
    ) {

        activeWarningId =
            latestWarning.warningId;

        let warningText = "";

        switch (latestWarning.warningType) {

            case "TWO_MINUTES_REMAINING":

                warningText =

                    "STINT WARNING — " +

                    "2 MINUTES OR LESS REMAINING";

                break;

            case "ONE_MINUTE_REMAINING":

                warningText =

                    "PIT REQUIRED SOON — " +

                    "1 MINUTE OR LESS REMAINING";

                break;

            case "MAXIMUM_REACHED":

                warningText =

                    "MAXIMUM STINT REACHED";

                break;
        }

        if (notice.textContent !== warningText) {

            notice.textContent = warningText;
        }
    }

    notice.hidden = false;
}


function clearStintWarnings() {

    displayedWarningIds.clear();

    activeWarningId = null;

    activeWarningContext = null;

    $("stintWarningNotice").hidden = true;

    $("stintWarningNotice").textContent = "";
}


/* =========================
   MY TEAM PIT TIMER
   ========================= */

function updatePitTimer() {

    const timer = snapshot.pitTimer;

    const panel = $("pitTimerPanel");

    if (
        !timer ||
        !timer.visible ||
        !snapshot.myTeam?.selected ||
        timer.teamId !== snapshot.myTeam.teamId
    ) {

        panel.hidden = true;

        return;
    }

    panel.hidden = false;

    panel.className = "pit-timer-panel";

    $("pitTimerTeam").textContent =

        `${snapshot.myTeam.teamName} | Kart #${timer.kartNumber}`;

    $("pitTimerValue").textContent =

        formatPitTime(timer.elapsedMillis);

    $("pitTimerMinimum").textContent =

        `Minimum Pit Time: ${formatPitTime(timer.minimumMillis)}`;

    const percentage =

        timer.minimumMillis > 0

            ? Math.min(
                100,
                timer.elapsedMillis /
                timer.minimumMillis * 100
            )

            : 0;

    $("pitTimerProgress").style.width =
        `${Math.max(0, percentage)}%`;

    let statusText = "";

    switch (timer.status) {

        case "BELOW_MINIMUM":

            statusText =

                `Remaining: ${formatLapTime(timer.remainingMillis)} s`;

            break;

        case "MINIMUM_REACHED":

            panel.classList.add("minimum-reached");

            statusText = "MINIMUM TIME REACHED";

            break;

        case "COMPLETED_VALID":

            panel.classList.add("completed-valid");

            statusText =

                "PIT COMPLETED | +" +

                formatLapTime(
                    timer.elapsedMillis -
                    timer.minimumMillis
                ) +

                " s above minimum";

            break;

        case "COMPLETED_INVALID":

            panel.classList.add("completed-invalid");

            statusText =

                "BELOW MINIMUM TIME | " +

                formatLapTime(timer.remainingMillis) +

                " s short";

            break;
    }

    if (!connected) {

        statusText += " | CONNECTION LOST";

    } else if (
        snapshot.race.status === "PAUSED" &&
        !timer.completed
    ) {

        statusText += " | PAUSED";

    } else if (
        snapshot.race.status === "FINISHED" &&
        !timer.completed
    ) {

        statusText =
            "RACE FINISHED — PIT LAP INCOMPLETE";
    }

    $("pitTimerStatus").textContent = statusText;
}


/* =========================
   RACE CONFIGURATION
   ========================= */

function openConfigurationDialog() {

    if (
        !connected ||
        !snapshot ||
        snapshot.race.status !== "NOT_STARTED"
    ) {

        return;
    }

    const config = snapshot.configuration;

    configurationError.textContent = "";

    configurationForm.reset();

    manualKartInputs.replaceChildren();

    laneCountInput.value =
        config?.pitLaneCount ?? "";

    minStintInput.value =
        config?.minStintMinutes ?? "";

    maxStintInput.value =
        config?.maxStintMinutes ?? "";

    minPitInput.value =
        config?.minPitSeconds ?? "";

    minimumPitStopsInput.value =
        config?.minimumPitStops ?? "";

    const mode =

        config && !config.automaticKartGeneration

            ? "manual"

            : "automatic";

    document.querySelector(
        `input[name="kartMode"][value="${mode}"]`
    ).checked = true;

    renderManualInputs(
        config?.initialPitKarts || []
    );

    if (!configurationDialog.open) {

        configurationDialog.showModal();
    }
}


function isAutomaticMode() {

    return document.querySelector(

        'input[name="kartMode"]:checked'

    ).value === "automatic";
}


function renderManualInputs(initialLanes = null) {

    const previousValues = Array.from(

        manualKartInputs.querySelectorAll("input")

    ).map(input => input.value);

    manualKartInputs.replaceChildren();

    const automatic = isAutomaticMode();

    automaticHint.hidden = !automatic;

    if (automatic) {

        return;
    }

    const laneCount =
        Number(laneCountInput.value);

    const hint = document.createElement("p");

    hint.className = "form-hint";

    hint.textContent =

        "Enter kart numbers from EXIT to ENTRY, separated by commas.";

    manualKartInputs.appendChild(hint);

    for (let index = 0; index < laneCount; index++) {

        const id = `manualLane${index + 1}`;

        const label =
            document.createElement("label");

        label.htmlFor = id;

        label.textContent =
            `Lane ${index + 1} — Kart numbers`;

        const input =
            document.createElement("input");

        input.id = id;

        input.type = "text";

        input.required = true;

        input.placeholder = "e.g. 10, 11, 12";

        input.value =

            initialLanes?.[index]

                ? initialLanes[index].join(", ")

                : previousValues[index] || "";

        manualKartInputs.append(label, input);
    }
}


laneCountInput.addEventListener("change", () => {

    renderManualInputs();
});


document.querySelectorAll(

    'input[name="kartMode"]'

).forEach(radio => {

    radio.addEventListener("change", () => {

        renderManualInputs();
    });
});


configurationForm.addEventListener(

    "submit",

    async event => {

        event.preventDefault();

        if (commandPending || !connected) {

            return;
        }

        configurationError.textContent = "";

        try {

            const configuration =
                readConfigurationForm();

            commandPending = true;

            renderDashboard();

            const savedConfiguration = await request(

                "/api/race/configuration",

                "POST",

                configuration
            );

            snapshot.configuration =
                savedConfiguration;

            configurationDialog.close();

        } catch (error) {

            configurationError.textContent =
                error.message;

        } finally {

            commandPending = false;

            renderDashboard();
        }
    }
);


function readConfigurationForm() {

    const pitLaneCount =
        Number(laneCountInput.value);

    const minStintMinutes =

        minStintInput.value === ""

            ? null

            : Number(minStintInput.value);

    const maxStintMinutes =

        maxStintInput.value === ""

            ? null

            : Number(maxStintInput.value);

    const minPitSeconds =
        Number(minPitInput.value);

    const minimumPitStops =

        minimumPitStopsInput.value === ""

            ? null

            : Number(minimumPitStopsInput.value);

    const automaticKartGeneration =
        isAutomaticMode();

    if (
        !Number.isInteger(pitLaneCount) ||
        pitLaneCount < 1 ||
        pitLaneCount > 10
    ) {

        throw new Error(
            "Select between 1 and 10 pit lanes."
        );
    }

    const positiveInteger = value =>

        Number.isInteger(value) &&

        value > 0 &&

        value <= 2147483647;

    if (!positiveInteger(minPitSeconds)) {

        throw new Error(

            "Minimum pit time must be a positive integer."
        );
    }

    if (
        minStintMinutes !== null &&
        !positiveInteger(minStintMinutes)
    ) {

        throw new Error(

            "Minimum stint time must be positive."
        );
    }

    if (
        maxStintMinutes !== null &&
        !positiveInteger(maxStintMinutes)
    ) {

        throw new Error(

            "Maximum stint time must be positive."
        );
    }

    if (
        minStintMinutes !== null &&
        maxStintMinutes !== null &&
        minStintMinutes > maxStintMinutes
    ) {

        throw new Error(

            "Minimum stint cannot exceed maximum stint."
        );
    }

    if (
        minimumPitStops !== null &&
        (
            !Number.isInteger(minimumPitStops) ||
            minimumPitStops < 0 ||
            minimumPitStops > 2147483647
        )
    ) {

        throw new Error(

            "Minimum pit stops must be a non-negative integer."
        );
    }

    let initialPitKarts = null;

    if (!automaticKartGeneration) {

        initialPitKarts = [];

        const usedNumbers = new Set(

            snapshot.race.teams.map(

                team => team.kartNumber
            )
        );

        for (
            let index = 1;
            index <= pitLaneCount;
            index++
        ) {

            const input =
                $(`manualLane${index}`);

            const parts = input.value

                .split(",")

                .map(value => value.trim());

            const lane = [];

            for (const part of parts) {

                if (
                    !/^\d+$/.test(part) ||
                    !positiveInteger(Number(part))
                ) {

                    throw new Error(

                        `Invalid kart number in Lane ${index}.`
                    );
                }

                const kartNumber = Number(part);

                if (usedNumbers.has(kartNumber)) {

                    throw new Error(

                        `Duplicate or already assigned kart: #${kartNumber}`
                    );
                }

                usedNumbers.add(kartNumber);

                lane.push(kartNumber);
            }

            initialPitKarts.push(lane);
        }
    }

    return {

        pitLaneCount,

        minStintMinutes,

        maxStintMinutes,

        minPitSeconds,

        minimumPitStops,

        automaticKartGeneration,

        initialPitKarts
    };
}


/* =========================
   REST API & RACE CONTROLS
   ========================= */

async function request(
    path,
    method = "GET",
    body = null
) {

    const options = { method };

    if (method === "GET") {

        options.cache = "no-store";
    }

    if (body !== null) {

        options.headers = {

            "Content-Type": "application/json"
        };

        options.body = JSON.stringify(body);
    }

    const response = await fetch(path, options);

    if (!response.ok) {

        let message =

            `Request failed (${response.status}).`;

        try {

            const error = await response.json();

            message =

                error.message ||

                error.detail ||

                error.error ||

                message;

        } catch (ignored) {
        }

        throw new Error(message);
    }

    if (response.status === 204) {

        return null;
    }

    return response.json();
}


async function sendSimulationCommand(command) {

    if (!connected || commandPending) {

        return;
    }

    commandPending = true;

    errorMessage.textContent = "";

    renderDashboard();

    try {

        const race = await request(

            `/api/simulation/${command}`,

            "POST"
        );

        snapshot.race = race;

        if (command.startsWith("speed/")) {

            snapshot.simulationSpeed =

                Number(command.split("/")[1]);
        }

        if (command === "reset") {

            snapshot.configuration = null;

            snapshot.pitLanes = [];

            snapshot.myTeam = {
                selected: false
            };

            snapshot.pitTimer = {
                visible: false
            };

            snapshot.stintStatus = {
                visible: false
            };

            snapshot.pitStopCounter = {
                visible: false
            };

            snapshot.stintWarnings = [];

            snapshot.standings = [];

            changingMyTeam = false;

            configurationPromptShown = false;

            clearStintWarnings();

            closePitDialog();

            closeMinimumStintWarning();
        }

    } catch (error) {

        errorMessage.textContent = error.message;

    } finally {

        commandPending = false;

        renderDashboard();

        if (
            command === "reset" &&
            !snapshot.configuration &&
            snapshot.race.status === "NOT_STARTED"
        ) {

            configurationPromptShown = true;

            openConfigurationDialog();
        }
    }
}


/* =========================
   EVENT LISTENERS
   ========================= */

startButton.addEventListener("click", () => {

    sendSimulationCommand("start");
});


pauseButton.addEventListener("click", () => {

    sendSimulationCommand("pause");
});


resumeButton.addEventListener("click", () => {

    sendSimulationCommand("resume");
});


resetButton.addEventListener("click", () => {

    if (
        window.confirm(
            "Reset the race and clear all race data?"
        )
    ) {

        sendSimulationCommand("reset");
    }
});


configurationButton.addEventListener("click", () => {

    openConfigurationDialog();
});


$("cancelConfigurationButton").addEventListener(
    "click",
    () => {

        if (!commandPending) {

            configurationDialog.close();
        }
    }
);


$("cancelPitButton").addEventListener(
    "click",
    () => {

        if (!commandPending) {

            closePitDialog();
        }
    }
);


configurationDialog.addEventListener(
    "cancel",
    event => {

        if (commandPending) {

            event.preventDefault();
        }
    }
);


pitDialog.addEventListener(
    "cancel",
    event => {

        event.preventDefault();

        if (!commandPending) {

            closePitDialog();
        }
    }
);


speedButtons.forEach(button => {

    button.addEventListener("click", () => {

        const speed =
            Number(button.dataset.speed);

        sendSimulationCommand(`speed/${speed}`);
    });
});


/* =========================
   TIME FORMATTING
   ========================= */

function formatRaceTime(milliseconds) {

    const totalSeconds =
        Math.floor(
            Math.max(0, milliseconds ?? 0) / 1000
        );

    const hours =
        Math.floor(totalSeconds / 3600);

    const minutes =
        Math.floor((totalSeconds % 3600) / 60);

    const seconds =
        totalSeconds % 60;

    return [

        String(hours).padStart(2, "0"),

        String(minutes).padStart(2, "0"),

        String(seconds).padStart(2, "0")

    ].join(":");
}


function formatLapTime(milliseconds) {

    if (
        milliseconds === null ||
        milliseconds === undefined
    ) {

        return "—";
    }

    return (milliseconds / 1000).toFixed(3);
}


function formatPitTime(milliseconds) {

    const totalMillis =
        Math.floor(
            Math.max(0, milliseconds ?? 0)
        );

    const minutes =
        Math.floor(totalMillis / 60000);

    const seconds =
        Math.floor((totalMillis % 60000) / 1000);

    const millis =
        totalMillis % 1000;

    return (

        String(minutes).padStart(2, "0") +

        ":" +

        String(seconds).padStart(2, "0") +

        "." +

        String(millis).padStart(3, "0")
    );
}


function formatStintTime(
    milliseconds,
    roundUp = false
) {

    if (
        milliseconds === null ||
        milliseconds === undefined
    ) {

        return "—";
    }

    const totalSeconds = roundUp

        ? Math.ceil(
            Math.max(0, milliseconds) / 1000
        )

        : Math.floor(
            Math.max(0, milliseconds) / 1000
        );

    const minutes =
        Math.floor(totalSeconds / 60);

    const seconds =
        totalSeconds % 60;

    return (

        String(minutes).padStart(2, "0") +

        ":" +

        String(seconds).padStart(2, "0")
    );
}


function formatGap(
    milliseconds,
    lapDifference,
    isLeader
) {

    if (isLeader) {

        return "—";
    }

    if (lapDifference > 0) {

        return (

            `+${lapDifference} ` +

            (lapDifference === 1 ? "LAP" : "LAPS")
        );
    }

    if (
        milliseconds === null ||
        milliseconds === undefined
    ) {

        return "—";
    }

    return `+${formatLapTime(milliseconds)}`;
}


/* =========================
   INITIALIZATION
   ========================= */

updateButtons();

connectWebSocket();