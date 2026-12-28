const $ = id => document.getElementById(id);
$("save").addEventListener("click", () => {
  const config = {
    profileName: $("profileName").value.trim() || "Pintiktok LIVE",
    revision: 1,
    product: { selectionMode: "ordinal", productIndex: Math.max(1, Math.min(50, Number($("productIndex").value)||1)), identityLock: $("identityLock").checked, identityFingerprint: null },
    schedule: { pinSeconds: Math.max(3, Math.min(3600, Number($("pinSeconds").value)||20)), unpinWaitSeconds: Math.max(1, Math.min(300, Number($("unpinWaitSeconds").value)||2)) },
    safety: { dryRun: $("dryRun").checked, verifyBeforeAction: $("verifyBeforeAction").checked, verifyAfterAction: $("verifyAfterAction").checked, pauseOnCaptcha: $("pauseOnCaptcha").checked, stopOnUiChange: true }
  };
  $("output").textContent = JSON.stringify(config, null, 2);
});
