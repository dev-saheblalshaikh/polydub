const form = document.querySelector("#job-form");
const jobsElement = document.querySelector("#jobs");
const loading = document.querySelector("#loading");
const fetchError = document.querySelector("#fetch-error");
const formMessage = document.querySelector("#form-message");
const playerPanel = document.querySelector("#player-panel");
const failedToggle = document.querySelector("#failed-toggle");
const themeToggle = document.querySelector("#theme-toggle");
let activePlayer = null;
let showFailed = false;
let lastJobs = [];
const visibleFailedIds = new Set();
const searchInput = document.querySelector("#search");
const sortSelect = document.querySelector("#sort");
const filterButtons = [...document.querySelectorAll("[data-language]")];
let languageFilter = "";
let totalJobs = 0;
const csrf = () =>
    decodeURIComponent(
        document.cookie
            .split("; ")
            .find((item) => item.startsWith("XSRF-TOKEN="))
            ?.split("=")[1] || "",
    );
const nativeFetch = window.fetch.bind(window);
window.fetch = async (url, options = {}) => {
    const request = { ...options, headers: { ...(options.headers || {}) } };
    if (["POST", "PUT", "DELETE", "PATCH"].includes(request.method))
        request.headers["X-XSRF-TOKEN"] = csrf();
    const response = await nativeFetch(url, request);
    if (response.status === 401) window.location.href = "/login.html";
    return response;
};
const outputsCache = new Map();
const languageNames = { en: "English", hi: "Hindi", mr: "Marathi" };

function text(element, value) {
    element.textContent = value || "";
}

function duration(job) {
    if (job.status !== "RUNNING" && job.status !== "QUEUED" && !job.finishedAt) return "—";
    const end =
        job.status === "RUNNING" || job.status === "QUEUED"
            ? Date.now()
            : Date.parse(job.finishedAt);
    let seconds = Math.max(
        0,
        Math.floor((end - Date.parse(job.createdAt)) / 1000),
    );
    const hours = Math.floor(seconds / 3600);
    seconds %= 3600;
    const minutes = Math.floor(seconds / 60);
    seconds %= 60;
    return `${hours ? `${hours}h ` : ""}${minutes ? `${minutes}m ` : ""}${seconds}s`;
}

function parseTime(value) {
    if (!value.trim()) return null;
    const parts = value.trim().split(":");
    if (parts.length > 3 || parts.some((part) => !/^\d+$/.test(part)))
        throw new Error("Time must be seconds, m:ss, or h:mm:ss.");
    const numbers = parts.map(Number);
    if (parts.length === 1) return numbers[0];
    if (numbers.slice(1).some((part) => part >= 60))
        throw new Error("Minutes and seconds must be less than 60.");
    return parts.length === 2
        ? numbers[0] * 60 + numbers[1]
        : numbers[0] * 3600 + numbers[1] * 60 + numbers[2];
}

function rangeLabel(job) {
    if (job.startSeconds == null && job.endSeconds == null) return "Full video";
    const format = (seconds) => {
        const hours = Math.floor(seconds / 3600);
        const minutes = Math.floor((seconds % 3600) / 60);
        const remainder = seconds % 60;
        return hours
            ? `${hours}:${String(minutes).padStart(2, "0")}:${String(remainder).padStart(2, "0")}`
            : `${minutes}:${String(remainder).padStart(2, "0")}`;
    };
    return `${format(job.startSeconds ?? 0)} – ${job.endSeconds == null ? "end" : format(job.endSeconds)}`;
}

function youtubeId(url) {
    try {
        const parsed = new URL(url);
        if (parsed.hostname === "youtu.be")
            return parsed.pathname.slice(1).split("/")[0];
        if (parsed.pathname.startsWith("/shorts/"))
            return parsed.pathname.split("/")[2];
        return parsed.searchParams.get("v");
    } catch (_) {
        return null;
    }
}

function makeJob(job) {
    const card = document.createElement("article");
    card.className = "job";
    card.dataset.id = job.id;
    const header = document.createElement("div");
    header.className = "job-header";
    const title = document.createElement("strong");
    const source = document.createElement("a");
    source.href = job.sourceUrl;
    source.target = "_blank";
    source.rel = "noopener";
    const sourceId = youtubeId(job.sourceUrl);
    text(source, sourceId ? `YouTube · ${sourceId}` : job.sourceUrl);
    title.append(source);
    const badge = document.createElement("span");
    badge.className = `badge ${job.status === "DONE" ? "done" : job.status === "FAILED" ? "failed" : ""}`;
    text(badge, job.status);
    header.append(title, badge);
    card.append(header);
    const chips = document.createElement("div");
    chips.className = "languages";
    (job.languages || []).forEach((language) => {
        const chip = document.createElement("span");
        text(chip, languageNames[language] || language);
        chips.append(chip);
    });
    card.append(chips);
    const thumbnail = document.createElement("img");
    thumbnail.alt = "Video thumbnail";
    thumbnail.loading = "lazy";
    const videoId = youtubeId(job.sourceUrl);
    thumbnail.src = videoId
        ? `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`
        : "";
    thumbnail.onerror = () => {
        thumbnail.replaceWith(
            Object.assign(document.createElement("span"), {
                className: "thumbnail-placeholder",
            }),
        );
    };
    const media = document.createElement("div");
    media.className = "job-media";
    media.append(thumbnail);
    card.append(media);
    const timing = document.createElement("p");
    timing.className = "muted job-time";
    text(
        timing,
        `${new Date(job.createdAt).toLocaleString()} · ${job.status === "RUNNING" ? "Elapsed" : "Total"}: ${duration(job)}`,
    );
    card.append(timing);
    const range = document.createElement("p");
    range.className = "job-range";
    text(range, rangeLabel(job));
    card.append(range);
    if (
        job.status === "QUEUED" ||
        job.status === "RUNNING" ||
        (job.status === "FAILED" && (job.progress ?? 0) > 0)
    ) {
        const progress = document.createElement("progress");
        progress.max = 100;
        progress.value = job.progress ?? 0;
        progress.title = `${job.progress ?? 0}%`;
        const stage = document.createElement("span");
        stage.className = "stage";
        text(stage, `${job.stage || "queued"} · ${job.progress ?? 0}%`);
        card.append(progress, stage);
    }
    if (job.status === "FAILED") {
        const details = document.createElement("details");
        const summary = document.createElement("summary");
        text(summary, "View details");
        const error = document.createElement("p");
        error.className = "error";
        text(error, job.error || "Dubbing failed.");
        details.append(summary, error);
        const retry = document.createElement("button");
        retry.type = "button";
        retry.className = "retry";
        text(retry, "↻ Retry");
        retry.addEventListener("click", () => retryJob(job, retry));
        card.append(retry, details);
    }
    if (job.status === "DONE") {
        const available = outputsCache.get(job.id);
        if (!available) {
            const checking = document.createElement("p");
            checking.className = "muted";
            text(checking, "Checking files...");
            card.append(checking);
            return card;
        }
        if (!available.length) {
            const missing = document.createElement("p");
            missing.className = "error";
            text(
                missing,
                "Video files are no longer available. Create the job again.",
            );
            card.append(missing);
            return card;
        }
        const actions = document.createElement("div");
        actions.className = "actions";
        available.forEach((language) => {
            const play = document.createElement("button");
            text(play, `▶ Play ${languageNames[language]}`);
            play.addEventListener("click", async () => {
                try {
                    await playVideo(job.id, language);
                } catch (error) {
                    text(fetchError, error.message);
                }
            });
            const download = document.createElement("a");
            download.href = `/api/jobs/${encodeURIComponent(job.id)}/output/${encodeURIComponent(language)}`;
            download.download = `polydub-${job.id}-${language}.mp4`;
            text(download, "Download");
            download.setAttribute(
                "aria-label",
                `Download ${languageNames[language]}`,
            );
            const output = document.createElement("span");
            output.className = "output";
            output.append(play, download);
            actions.append(output);
        });
        card.append(actions);
    }
    return card;
}

async function retryJob(job, button) {
    button.disabled = true;
    try {
        const response = await fetch("/api/jobs", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                sourceUrl: job.sourceUrl,
                languages: job.languages,
                numSpeakers: job.numSpeakers,
                startSeconds: job.startSeconds,
                endSeconds: job.endSeconds,
            }),
        });
        if (!response.ok) throw new Error("Could not retry job");
        await loadJobs();
    } catch (error) {
        button.disabled = false;
        text(fetchError, error.message);
    }
}

function matchesFilters(job) {
    if (languageFilter && !job.languages.includes(languageFilter)) return false;
    const query = searchInput.value.trim().toLowerCase();
    if (!query) return true;
    return [
        job.sourceUrl,
        job.status,
        ...job.languages.map((language) => languageNames[language]),
    ]
        .join(" ")
        .toLowerCase()
        .includes(query);
}

async function playVideo(id, language) {
    closePlayer();
    const response = await fetch(
        `/api/jobs/${encodeURIComponent(id)}/output/${encodeURIComponent(language)}`,
    );
    if (response.status === 404) {
        outputsCache.delete(id);
        await loadJobs();
        throw new Error("Video file is no longer available.");
    }
    if (!response.ok) throw new Error(`Could not load ${language} output`);
    const url = URL.createObjectURL(await response.blob());
    const video = document.createElement("video");
    video.controls = true;
    video.src = url;
    const close = document.createElement("button");
    close.className = "player-close";
    text(close, "Close");
    close.addEventListener("click", closePlayer);
    playerPanel.replaceChildren(close, video);
    playerPanel.hidden = false;
    activePlayer = { url, video };
    try {
        await video.play();
    } catch (_) {
        text(
            fetchError,
            "This browser can't play this video. Download it instead.",
        );
    }
}

function applyTheme(theme) {
    document.documentElement.classList.toggle("dark", theme === "dark");
    document.documentElement.classList.toggle("light", theme === "light");
    themeToggle.textContent = theme === "dark" ? "☀" : "☾";
}

const savedTheme = localStorage.getItem("polydub-theme");
fetch("/api/auth/me")
    .then((response) => (response.ok ? response.json() : null))
    .then((user) =>
        text(document.querySelector("#user-name"), user && user.name),
    )
    .catch(() => {});
document.querySelector("#logout").addEventListener("click", async () => {
    await fetch("/api/auth/logout", { method: "POST" });
    window.location.href = "/login.html";
});
applyTheme(
    savedTheme ||
        (matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light"),
);
themeToggle.addEventListener("click", () => {
    const next = document.documentElement.classList.contains("dark")
        ? "light"
        : "dark";
    localStorage.setItem("polydub-theme", next);
    applyTheme(next);
});

function closePlayer() {
    if (!activePlayer) return;
    activePlayer.video.pause();
    URL.revokeObjectURL(activePlayer.url);
    activePlayer = null;
    playerPanel.replaceChildren();
    playerPanel.hidden = true;
}

function renderJobs() {
    const openErrors = new Set(
        [...jobsElement.querySelectorAll("article")]
            .filter((card) => card.querySelector("details")?.open)
            .map((card) => card.dataset.id),
    );
    lastJobs
        .filter((job) => job.status !== "FAILED")
        .forEach((job) => visibleFailedIds.delete(job.id));
    lastJobs
        .filter((job) => job.status === "FAILED")
        .forEach((job) => {
            if (jobsElement.querySelector(`[data-id="${job.id}"]`))
                visibleFailedIds.add(job.id);
        });
    const failed = lastJobs.filter((job) => job.status === "FAILED");
    text(
        failedToggle,
        `${showFailed ? "Hide" : "Show"} failed (${failed.length})`,
    );
    text(document.querySelector("#stat-total"), String(totalJobs));
    text(
        document.querySelector("#stat-completed"),
        String(lastJobs.filter((job) => job.status === "DONE").length),
    );
    text(document.querySelector("#stat-failed"), String(failed.length));
    const visible = lastJobs.filter(
        (job) =>
            matchesFilters(job) &&
            (job.status !== "FAILED" ||
                showFailed ||
                visibleFailedIds.has(job.id)),
    );
    visible.sort(
        (a, b) =>
            (sortSelect.value === "oldest" ? 1 : -1) *
            (Date.parse(a.createdAt) - Date.parse(b.createdAt)),
    );
    jobsElement.replaceChildren(...visible.map(makeJob));
    if (!visible.length) {
        const empty = document.createElement("p");
        empty.className = "empty";
        text(
            empty,
            lastJobs.length
                ? "No dubs match these filters."
                : "No dubs yet. Paste a YouTube link to create one.",
        );
        jobsElement.append(empty);
    }
    [...jobsElement.children].forEach((card) => {
        if (openErrors.has(card.dataset.id))
            card.querySelector("details")?.setAttribute("open", "");
    });
}

async function loadJobs() {
    try {
        const response = await fetch("/api/jobs?page=0&size=100");
        if (!response.ok) throw new Error("Could not load jobs");
        const page = await response.json();
        await Promise.all(
            page.content
                .filter(
                    (job) => job.status === "DONE" && !outputsCache.has(job.id),
                )
                .map(async (job) => {
                    try {
                        const outputResponse = await fetch(
                            `/api/jobs/${encodeURIComponent(job.id)}/outputs`,
                        );
                        if (!outputResponse.ok)
                            throw new Error("output check failed");
                        outputsCache.set(
                            job.id,
                            (await outputResponse.json()).available || [],
                        );
                    } catch (_) {
                        outputsCache.delete(job.id);
                    }
                }),
        );
        lastJobs = page.content;
        totalJobs = page.totalElements ?? page.content.length;
        text(fetchError, "");
        loading.hidden = true;
        renderJobs();
    } catch (error) {
        text(fetchError, error.message);
        loading.hidden = true;
    }
}

document.addEventListener("keydown", (event) => {
    if (event.key === "Escape") closePlayer();
});
failedToggle.addEventListener("click", () => {
    showFailed = !showFailed;
    failedToggle.setAttribute("aria-checked", String(showFailed));
    const update = () => {
        if (!showFailed) {
            visibleFailedIds.clear();
            jobsElement.replaceChildren();
        }
        renderJobs();
    };
    if (document.startViewTransition) document.startViewTransition(update);
    else update();
});

form.addEventListener("submit", async (event) => {
    event.preventDefault();
    text(formMessage, "Creating job…");
    const languages = [
        ...form.querySelectorAll("input[name=language]:checked"),
    ].map((input) => input.value);
    const speakers = form.elements.numSpeakers.value;
    try {
        const body = { sourceUrl: form.elements.sourceUrl.value, languages };
        if (speakers) body.numSpeakers = Number(speakers);
        body.startSeconds = parseTime(form.elements.startTime.value);
        body.endSeconds = parseTime(form.elements.endTime.value);
        if (
            body.endSeconds != null &&
            body.endSeconds <= (body.startSeconds ?? 0)
        )
            throw new Error("End time must be greater than start time.");
        const response = await fetch("/api/jobs", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(body),
        });
        if (!response.ok) {
            const error = await response.json();
            throw new Error(error.message || "Could not create job");
        }
        form.reset();
        text(formMessage, "Job created.");
        await loadJobs();
    } catch (error) {
        text(formMessage, error.message);
    }
});

searchInput.addEventListener("input", renderJobs);
sortSelect.addEventListener("change", renderJobs);
filterButtons.forEach((button) => {
    button.addEventListener("click", () => {
        languageFilter = button.dataset.language;
        filterButtons.forEach((other) =>
            other.setAttribute("aria-pressed", String(other === button)),
        );
        renderJobs();
    });
});

loadJobs();
setInterval(loadJobs, 5000);
