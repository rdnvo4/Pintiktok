# Pintiktok Web Pin – Android architecture

```text
Android MainActivity
├── Control tab
│   └── Local HTML/CSS/JS dashboard
│       └── localStorage config (exportable JSON)
└── TikTok LIVE tab
    └── Android WebView (HTTPS tiktok.com only)
```

## Security boundaries
- No `addJavascriptInterface` is exposed to TikTok pages.
- Dashboard assets are local and separate from the remote TikTok origin.
- Remote navigation is restricted to HTTPS `tiktok.com` subdomains.
- SSL certificate errors are cancelled, never ignored.
- File access and content access are disabled for the remote LIVE WebView.
- The dashboard does not control the TikTok page yet.

## Next implementation tasks
1. Verify TikTok-supported login and LIVE management in Android WebView.
2. Add a native configuration repository so dashboard and Accessibility service read the same profile.
3. Add a manual target-inspection screen and dry-run evidence capture.
4. Add Supabase Auth and safe profile synchronization.
5. Only after verified UI support, implement narrowly scoped actions with explicit pre/post state checks.
