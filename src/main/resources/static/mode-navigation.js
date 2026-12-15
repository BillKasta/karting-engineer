"use strict";

(() => {

    const header =
        document.querySelector(".main-header");

    if (!header) {

        return;
    }

    let switching = false;
    let leaving = false;

    const container =
        document.createElement("div");

    container.style.display = "flex";
    container.style.gap = "8px";
    container.style.flexWrap = "wrap";

    header.style.display = "flex";
    header.style.justifyContent = "space-between";
    header.style.alignItems = "center";
    header.style.flexWrap = "wrap";
    header.style.gap = "20px";

    const simulationButton =
        document.createElement("button");

    simulationButton.textContent =
        "SIMULATION MODE";

    simulationButton.style.background =
        "#1d4ed8";

    simulationButton.style.borderColor =
        "#60a5fa";

    simulationButton.disabled = true;

    simulationButton.style.opacity = "1";

    simulationButton.setAttribute(
        "aria-pressed",
        "true"
    );

    const liveButton =
        document.createElement("button");

    liveButton.textContent =
        "LIVE MODE";

    liveButton.className =
        "secondary-button";

    liveButton.setAttribute(
        "aria-pressed",
        "false"
    );

    container.append(
        simulationButton,
        liveButton
    );

    header.appendChild(container);

    const modeError =
        document.createElement("p");

    modeError.setAttribute("role", "alert");

    modeError.style.color = "#f87171";

    modeError.style.fontSize = "13px";

    modeError.style.margin = "10px 24px";

    modeError.hidden = true;

    header.insertAdjacentElement(
        "afterend",
        modeError
    );


    liveButton.addEventListener(
        "click",
        async () => {

            if (switching) {

                return;
            }

            switching = true;

            liveButton.disabled = true;

            modeError.hidden = true;

            try {

                const response = await fetch(

                    "/api/mode",

                    {
                        method: "POST",

                        headers: {
                            "Content-Type":
                                "application/json"
                        },

                        body: JSON.stringify({

                            operatingMode: "LIVE"
                        }),

                        signal:
                            AbortSignal.timeout(15000)
                    }
                );

                if (response.status === 409) {

                    throw new Error(

                        "Reset the simulation before " +

                        "switching to Live Mode."
                    );
                }

                if (!response.ok) {

                    throw new Error(

                        "Unable to switch mode (" +

                        response.status + ")."
                    );
                }

                const result =
                    await response.json();

                if (result.operatingMode !== "LIVE") {

                    throw new Error(
                        "Mode switching was not confirmed."
                    );
                }

                leaving = true;

                window.location.href =
                    "/live.html";

            } catch (error) {

                modeError.textContent =
                    error.message;

                modeError.hidden = false;

                switching = false;

                liveButton.disabled = false;
            }
        }
    );


    async function checkCurrentMode() {

        if (leaving) {

            return;
        }

        if (!switching) {

            try {

                const response = await fetch(

                    "/api/mode",

                    {
                        cache: "no-store",

                        signal:
                            AbortSignal.timeout(5000)
                    }
                );

                if (response.ok) {

                    const mode =
                        await response.json();

                    if (mode.operatingMode === "LIVE") {

                        leaving = true;

                        window.location.replace(
                            "/live.html"
                        );

                        return;
                    }
                }

            } catch (error) {

                // Existing simulation connection
                // handles its own connection status.
            }
        }

        setTimeout(
            checkCurrentMode,
            2000
        );
    }

    window.addEventListener(
        "pagehide",
        () => {

            leaving = true;
        }
    );

    checkCurrentMode();

})();