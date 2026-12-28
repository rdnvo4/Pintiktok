import { contextBridge } from "electron";
contextBridge.exposeInMainWorld("pintiktok", {
  platform: "pc",
  appVersion: "0.1.0"
});
