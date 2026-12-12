chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({
    id: "openInQQRef",
    title: "📖 Buka di Quick Qur'an Ref: '%s'",
    contexts: ["selection"]
  });
});

chrome.contextMenus.onClicked.addListener((info, tab) => {
  if (info.menuItemId === "openInQQRef" && info.selectionText) {
    const text = info.selectionText.trim();
    const url = `qqref://${encodeURIComponent(text)}`;
    chrome.tabs.create({ url: url, active: false }, (newTab) => {
      setTimeout(() => {
        if (newTab && newTab.id) {
          chrome.tabs.remove(newTab.id);
        }
      }, 500);
    });
  }
});
