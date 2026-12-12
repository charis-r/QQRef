chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({
    id: "openInQQRef",
    title: "📖 Buka di Quick Qur'an Ref: '%s'",
    contexts: ["selection"]
  });
});

chrome.contextMenus.onClicked.addListener((info, tab) => {
  if (info.menuItemId === "openInQQRef" && info.selectionText && tab && tab.id) {
    const text = info.selectionText.trim();
    const uri = "qqref://" + encodeURIComponent(text);

    chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: (url) => {
        window.location.href = url;
      },
      args: [uri]
    });
  }
});
