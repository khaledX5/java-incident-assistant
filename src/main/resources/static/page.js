// Shows the latest incidents and, for the open one, which passage each claim comes from. A second view lists
// the alerts that no document explains.
// Alerts, runbooks and model answers are untrusted text: they only ever reach the page as text nodes.

const API = "/api/v1/incidents";
const MISSING_RUNBOOKS_API = "/api/v1/missing-runbooks";
const MISSING_RUNBOOKS = "missing-runbooks";
const SVG = "http://www.w3.org/2000/svg";
const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const WAIT_WHILE_PENDING = 3_000;
const WAIT_OTHERWISE = 15_000;

const STATUS = {
    PENDING: "Waiting",
    DIAGNOSED: "Diagnosed",
    NOT_ENOUGH_EVIDENCE: "Not enough evidence",
    ANSWER_REJECTED: "Answer rejected",
};

// What to show in place of the map when there is no diagnosis.
const WITHOUT_DIAGNOSIS = {
    PENDING: {
        gap: "Still reading",
        title: "Waiting for an explanation",
        text: "The alert has arrived. Its answer appears here by itself.",
    },
    NOT_ENOUGH_EVIDENCE: {
        gap: "Nothing the team wrote explains this alert",
        title: "Not enough evidence",
        text: "No cause is given, because it would be a guess.",
        next: "Once this is solved, add a runbook, so that the next alert like it gets an answer.",
    },
    ANSWER_REJECTED: {
        gap: "No source that can be trusted",
        title: "Answer rejected",
        text: "The model gave an answer that could not be read or named a source it was never shown. It was thrown away.",
        next: "Look for the cause by hand.",
    },
};

const nav = document.getElementById("incidents");
const main = document.getElementById("incident");
const connection = document.getElementById("connection");
const more = document.getElementById("more");

let incidents = [];
let shown = "";
let lastAnswer = null;
let timer;

function element(tag, attributes = {}, ...children) {
    const node = document.createElement(tag);
    Object.entries(attributes).forEach(([name, value]) => node.setAttribute(name, value));
    node.append(...children);
    return node;
}

function vector(tag, attributes, ...children) {
    const node = document.createElementNS(SVG, tag);
    Object.entries(attributes).forEach(([name, value]) => node.setAttribute(name, value));
    node.append(...children);
    return node;
}

/** Turns `code` in backticks into code elements. */
function prose(text) {
    return text.split(/`([^`\n]+)`/).map((part, index) => (index % 2 ? element("code", {}, part) : part));
}

function time(instant) {
    const date = new Date(instant);
    const isToday = date.toDateString() === new Date().toDateString();
    const day = isToday ? {} : { day: "numeric", month: "short" };
    return date.toLocaleString("en-GB", { ...day, hour: "2-digit", minute: "2-digit" });
}

function showList(openId) {
    const focused = nav.contains(document.activeElement) ? document.activeElement.hash : null;
    nav.replaceChildren(
        ...incidents.map(({ id, status, alert }) => {
            const mark = `#mark-${status.toLowerCase().replaceAll("_", "-")}`;
            const link = element(
                "a",
                { href: `#${id}`, title: alert.name },
                element("strong", {}, alert.name),
                element(
                    "span",
                    {},
                    vector("svg", { "aria-hidden": "true" }, vector("use", { href: mark })),
                    `${STATUS[status]}, ${time(alert.startsAt)}`,
                ),
            );
            if (id === openId) {
                link.setAttribute("aria-current", "page");
            }
            return link;
        }),
    );
    if (focused) {
        [...nav.children].find((link) => link.hash === focused)?.focus({ preventScroll: true });
    }
}

function about(alert) {
    const facts = [alert.service, alert.severity, `since ${time(alert.startsAt)}`].filter(Boolean).join(", ");
    return [facts, alert.summary, alert.description]
        .filter(Boolean)
        .map((line) => element("p", { class: "about" }, line));
}

function claim(title, text, ...rest) {
    return element("article", { class: "claim" }, element("h3", {}, title), element("p", {}, ...prose(text)), ...rest);
}

function emptyMap(status) {
    const { gap, title, text, next } = WITHOUT_DIAGNOSIS[status];
    const rest = next ? [element("p", { class: "next" }, next)] : [];
    return element(
        "div",
        { class: "map" },
        element("h2", {}, "What the team wrote"),
        element("h2", {}, "What follows from it"),
        element("div", { class: "gap" }, gap),
        element("div", { class: "claims" }, claim(title, text, ...rest)),
    );
}

/** Above everything else, because the steps may come from the change that is not valid. */
function conflictNote(conflicts) {
    return element(
        "section",
        { class: "conflict" },
        element("h2", {}, "More than one change of the same section"),
        element("p", {}, "None of them is newer, and the steps below may mix them. Find out which one is valid before you act."),
        element("ul", {}, ...conflicts.map(({ title, section }) => element("li", {}, `${title}, ${section}`))),
    );
}

/** A document the model has not seen. No thread leads to it, because no claim rests on it. */
function alsoCheck({ title }) {
    return element(
        "div",
        { class: "also" },
        element("h3", {}, "Also check"),
        element("p", {}, "This also fits the alert. The explanation above does not use it."),
        element("div", { class: "source" }, element("strong", {}, title)),
    );
}

const keyOf = (citation) => JSON.stringify([citation.documentId, citation.section]);

function evidenceMap({ cause, nextSteps, alsoCheck: other }) {
    const statements = [cause, ...nextSteps];
    const titles = ["Likely cause", "First", ...nextSteps.slice(1).map(() => "Then")];
    // One box per passage, however many claims use it, in the order the claims need them.
    const passages = new Map(statements.flatMap((s) => s.citations).map((c) => [keyOf(c), c]));

    const sources = new Map(
        [...passages].map(([key, { title, section }]) => [
            key,
            element("div", { class: "source" }, element("strong", {}, title), section),
        ]),
    );
    const claims = statements.map(({ text, citations }, index) =>
        claim(
            titles[index],
            text,
            element(
                "ul",
                { class: "from", "aria-label": "Sources" },
                ...citations.map(({ title, section }) => element("li", {}, `${title}, ${section}`)),
            ),
        ),
    );
    const threads = statements.flatMap(({ citations }, index) =>
        citations.map((citation) => ({
            source: sources.get(keyOf(citation)),
            claim: claims[index],
            path: vector("path", { pathLength: "1" }),
        })),
    );

    const map = element(
        "div",
        { class: "map" },
        element("h2", { "aria-hidden": "true" }, "What the team wrote"),
        element("h2", {}, "What follows from it"),
        // Hidden from screen readers, because every claim lists its own sources.
        element("div", { class: "sources", "aria-hidden": "true" }, ...sources.values()),
        element("div", { class: "claims" }, ...claims),
        ...(other ? [alsoCheck(other)] : []),
        vector("svg", { class: "threads", "aria-hidden": "true", "data-new": "" }, ...threads.map((t) => t.path)),
    );
    new ResizeObserver(() => draw(map, threads)).observe(map);
    [...sources.values(), ...claims].forEach((box) => pointOut(map, box, threads));
    return map;
}

function draw(map, threads) {
    const origin = map.getBoundingClientRect();
    threads.forEach(({ source, claim: target, path }) => {
        const from = source.getBoundingClientRect();
        const to = target.getBoundingClientRect();
        const [x1, y1] = [from.right - origin.left, from.top + from.height / 2 - origin.top];
        const [x2, y2] = [to.left - origin.left, to.top + to.height / 2 - origin.top];
        const middle = (x1 + x2) / 2;
        path.setAttribute("d", `M${x1} ${y1}C${middle} ${y1} ${middle} ${y2} ${x2} ${y2}`);
    });
}

/** While the pointer is on a box, only what belongs to it stays in full colour. */
function pointOut(map, box, threads) {
    const related = threads.filter((thread) => thread.source === box || thread.claim === box);
    const nodes = [box, ...related.flatMap((thread) => [thread.source, thread.claim, thread.path])];
    box.addEventListener("pointerenter", () => {
        map.setAttribute("data-pointed", "");
        nodes.forEach((node) => node.setAttribute("data-related", ""));
    });
    box.addEventListener("pointerleave", () => {
        map.removeAttribute("data-pointed");
        nodes.forEach((node) => node.removeAttribute("data-related"));
    });
}

function showIncident(incident) {
    const { alert, status, diagnosis } = incident;
    document.title = `${alert.name}: ${STATUS[status]}`;
    main.replaceChildren(
        element("h1", {}, alert.name),
        ...about(alert),
        ...(diagnosis?.conflicts.length ? [conflictNote(diagnosis.conflicts)] : []),
        diagnosis ? evidenceMap(diagnosis) : emptyMap(status),
    );
}

function showNote(title, ...content) {
    document.title = title;
    main.replaceChildren(element("h1", {}, title), element("p", { class: "note" }, ...content));
}

function missingRunbook({ alertName, service, refusals, firstSeen, lastSeen, latestIncident }) {
    const seen = refusals === 1 ? `seen ${time(lastSeen)}` : `first ${time(firstSeen)}, last ${time(lastSeen)}`;
    return element(
        "li",
        { class: "missing" },
        element("p", { class: "refusals" }, element("strong", {}, refusals), refusals === 1 ? " time" : " times"),
        element(
            "div",
            {},
            element("h2", {}, element("a", { href: `#${latestIncident}` }, alertName)),
            element("p", {}, [service, seen].filter(Boolean).join(", ")),
        ),
    );
}

function showMissingRunbooks(missing) {
    if (missing.length === 0) {
        showNote("Missing runbooks", "None right now. An alert is listed here when nothing the team wrote explains it.");
        return;
    }
    showNote(
        "Missing runbooks",
        "Nothing the team wrote explains these alerts. The most repeated come first, and an alert leaves the list " +
            "when it fires again and gets a diagnosis.",
    );
    main.append(element("ol", { class: "gaps" }, ...missing.map(missingRunbook)));
}

async function get(url) {
    const response = await fetch(url, { headers: { Accept: "application/json" } });
    if (response.status === 404) {
        return null;
    }
    if (!response.ok) {
        throw new Error(`${url} answered ${response.status}`);
    }
    return response.json();
}

/** An address can point to an incident that is no longer among the latest. */
async function findIncident(id) {
    return incidents.find((one) => one.id === id) ?? (UUID.test(id) ? get(`${API}/${id}`) : null);
}

async function show() {
    const id = location.hash.slice(1);
    more.hidden = id === MISSING_RUNBOOKS;
    if (!id && incidents.length === 0) {
        showList(null);
        showNote("No incidents yet", "Let Alertmanager send its webhooks to ", element("code", {}, "/api/v1/alerts"), ".");
        return;
    }
    if (!id) {
        // Pins the newest one, so that the next alert does not replace what somebody is reading.
        history.replaceState(null, "", `#${incidents[0].id}`);
        return show();
    }
    showList(id);
    const answer = id === MISSING_RUNBOOKS ? await get(MISSING_RUNBOOKS_API) : await findIncident(id);
    if (id !== location.hash.slice(1)) {
        return;
    }
    const content = JSON.stringify([id, answer]);
    if (content === shown) {
        return;
    }
    shown = content;
    if (id === MISSING_RUNBOOKS) {
        showMissingRunbooks(answer);
    } else if (answer) {
        showIncident(answer);
    } else {
        showNote("Incident not found", "There is no incident at this address. Open one from the list above.");
    }
}

function reportSilence(error) {
    console.error(error);
    connection.textContent = lastAnswer
        ? `The service does not answer. This is what it said at ${time(lastAnswer)}.`
        : "The service does not answer. Trying again.";
}

async function refresh() {
    clearTimeout(timer);
    try {
        incidents = await get(API);
        await show();
        lastAnswer = new Date();
        connection.textContent = "";
    } catch (error) {
        reportSilence(error);
    }
    const isWaiting = incidents.some((incident) => incident.status === "PENDING");
    if (!document.hidden) {
        timer = setTimeout(refresh, isWaiting ? WAIT_WHILE_PENDING : WAIT_OTHERWISE);
    }
}

addEventListener("hashchange", async () => {
    // From what is loaded already, so that it also works while the service does not answer.
    await show().catch(reportSilence);
    nav.querySelector("[aria-current]")?.scrollIntoView({ block: "nearest", inline: "nearest" });
    if (!nav.contains(document.activeElement)) {
        // The link was below or inside of what it replaced, so reading goes on at the top of the new view.
        main.focus({ preventScroll: true });
        scrollTo(0, 0);
    }
});
document.addEventListener("visibilitychange", () => (document.hidden ? clearTimeout(timer) : refresh()));
refresh();
