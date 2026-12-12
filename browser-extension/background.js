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
    const url = `qqref://${encodeURIComponent(text)}`;
    chrome.tabs.update(tab.id, { url: url });
  }
});
