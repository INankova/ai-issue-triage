// Shows why an htmx action failed (P8.7). htmx swaps nothing on an error answer, so without this a failed click looks
// like nothing happened. textContent, never innerHTML: whatever the server answered is shown as text.
document.addEventListener("htmx:responseError", (event) => {
    const answer = event.detail.xhr;
    const plainText = (answer.getResponseHeader("Content-Type") || "").startsWith("text/plain");
    show(plainText ? answer.responseText : `That didn't work (${answer.status}). Reload the page and try again.`);
});
document.addEventListener("htmx:sendError", () => show("Can't reach the server. Check the connection and try again."));

function show(text) {
    const notice = document.getElementById("notice");
    if (notice) {
        notice.textContent = text;
        notice.hidden = false;
    }
}
