const form = document.querySelector("#job-form");
const jobsElement = document.querySelector("#jobs");
const loading = document.querySelector("#loading");
const fetchError = document.querySelector("#fetch-error");
const formMessage = document.querySelector("#form-message");
const playerPanel = document.querySelector("#player-panel");
let activePlayer = null;

function text(element, value) {
    element.textContent = value || "";
}

function makeJob(job) {
    const card = document.createElement("article");
    card.className = "job";
    const header = document.createElement("div");
    header.className = "job-header";
    const title = document.createElement("strong");
    text(title, job.sourceUrl);
    const badge = document.createElement("span");
    badge.className = `badge ${job.status === "DONE" ? "done" : job.status === "FAILED" ? "failed" : ""}`;
    text(badge, job.status);
    header.append(title, badge);
    card.append(header);
    if (job.status === "FAILED") {
        const error = document.createElement("p");
        error.className = "error";
        text(error, job.error);
        card.append(error);
    }
    if (
        job.status === "QUEUED" ||
        job.status === "RUNNING" ||
        job.status === "FAILED"
    ) {
        const progress = document.createElement("progress");
        progress.max = 100;
        progress.value = job.progress ?? 0;
        progress.title = `${job.progress ?? 0}%`;
        const stage = document.createElement("span");
        text(stage, ` ${job.stage || "queued"}`);
        card.append(progress, stage);
    }
    if (job.status === "DONE") {
        const actions = document.createElement("div");
        actions.className = "actions";
        job.languages.forEach((language) => {
            const play = document.createElement("button");
            text(play, `Play ${language}`);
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
            text(download, `Download ${language}`);
            actions.append(play, download);
        });
        card.append(actions);
    }
    return card;
}

async function playVideo(id, language) {
    if (activePlayer) {
        activePlayer.video.pause();
        URL.revokeObjectURL(activePlayer.url);
        activePlayer.video.remove();
    }
    const response = await fetch(
        `/api/jobs/${encodeURIComponent(id)}/output/${encodeURIComponent(language)}`,
    );
    if (!response.ok) throw new Error(`Could not load ${language} output`);
    const url = URL.createObjectURL(await response.blob());
    const video = document.createElement("video");
    video.controls = true;
    video.src = url;
    playerPanel.replaceChildren(video);
    playerPanel.hidden = false;
    activePlayer = { url, video };
    await video.play();
}

async function loadJobs() {
    try {
        const response = await fetch("/api/jobs?page=0&size=100");
        if (!response.ok) throw new Error("Could not load jobs");
        const page = await response.json();
        text(fetchError, "");
        loading.hidden = true;
        jobsElement.replaceChildren(...page.content.map(makeJob));
    } catch (error) {
        text(fetchError, error.message);
        loading.hidden = true;
    }
}

form.addEventListener("submit", async (event) => {
    event.preventDefault();
    text(formMessage, "Creating job…");
    const languages = [
        ...form.querySelectorAll("input[name=language]:checked"),
    ].map((input) => input.value);
    const speakers = form.elements.numSpeakers.value;
    const body = { sourceUrl: form.elements.sourceUrl.value, languages };
    if (speakers) body.numSpeakers = Number(speakers);
    try {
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

loadJobs();
setInterval(loadJobs, 5000);
