import { randomUUID } from "node:crypto";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { writeFile } from "node:fs/promises";
import { homedir, release, tmpdir } from "node:os";
import { join } from "node:path";
import { joinUrls } from "@landrop/lan-server/app";
import { startHost } from "@landrop/lan-server/host";
import { isAllowedOrigin } from "@landrop/lan-server/origin";
import { DEFAULT_LAN_PORT, routes } from "@landrop/protocol";
import { BrowserWindow, Menu, Notification, Tray, app, nativeImage, clipboard, dialog, ipcMain, powerMonitor, powerSaveBlocker, shell, ShareMenu, type MenuItemConstructorOptions } from "electron";
import QRCode from "qrcode";
import { describeMessage, isNewer, releaseFrom, type Release } from "./notices";
import { sendFeedback, sendUsagePing, type UsagePing } from "./usage";
import { canReplaceInPlace, checksumOf, downloadInstaller, installOnMac, installOnWindows, runningBundle } from "./updater";

/**
 * LANDrop for Mac and Windows: runs the LANDrop host from the menu bar or system tray, so phones on this
 * Wi-Fi can reach it whenever the computer is awake. With the user's permission it starts at login and keeps
 * the computer from idling to sleep while plugged in.
 */

// Overridable like the terminal server's, so a development build can run beside the installed app.
const PORT = Number(process.env.LANDROP_PORT ?? DEFAULT_LAN_PORT);
// The same place `npm start` uses, so history is shared whichever way LANDrop runs. Each network gets its own folder in it.
const DATA_DIR = process.env.LANDROP_DATA_DIR ?? join(homedir(), ".landrop");
const WEB_DIR = app.isPackaged ? join(process.resourcesPath, "web") : join(__dirname, "../../web/out");
const MAC = process.platform === "darwin";
// The Mac menu bar tints a template image to match; the Windows tray needs the full-colour icon.
const ICON = MAC ? join(__dirname, "../assets/trayTemplate.png") : nativeImage.createFromPath(join(__dirname, "../assets/icon.png")).resize({ width: 32, height: 32 });
const COMPUTER = MAC ? "Mac" : "computer";
const TRAY = MAC ? "menu bar" : "system tray";
const REPO = "engineer-dilnawaz/landrop";
const WEBSITE = "https://landdrop.vercel.app";
// Overridable so feedback can be tried against a local stand-in; a development build never sends it otherwise.
const FEEDBACK_API = process.env.LANDROP_FEEDBACK_URL ?? `${WEBSITE}/api/feedback`;
// Overridable so the update flow can be tried against a local stand-in for GitHub.
// Overridable so the ping can be tried against a local stand-in; a development build never pings otherwise.
const USAGE_URL = process.env.LANDROP_USAGE_URL ?? `${WEBSITE}/api/ping`;
const RELEASES_URL = process.env.LANDROP_RELEASES_URL ?? `https://api.github.com/repos/${REPO}/releases/latest`;

/** How often a running LANDrop looks for a newer release. */
const UPDATE_CHECK_MS = 6 * 60 * 60 * 1000;

interface Settings {
  askedAboutLogin: boolean;
  keepAwake: boolean;
  notifications: boolean;
  /** Show the message itself in notifications, not just that one arrived. */
  previews: boolean;
  /** The newest release the user was already told about, so each one is announced once. */
  announcedVersion?: string;
  /** The version that last ran, so the first launch after an update can show what's new. */
  lastRunVersion?: string;
  /** Whether to send the anonymous usage ping (see usage.ts). On unless turned off in the menu. */
  usage: boolean;
  /** Random, made the first time a ping is sent; it tells installs apart and identifies no one. */
  installId?: string;
}

/** Where an update is: shown in the chat window's header and the menus. */
type UpdateState =
  | { phase: "idle" }
  | { phase: "available"; version: string }
  | { phase: "downloading"; version: string; received: number; total: number }
  | { phase: "ready"; version: string }
  | { phase: "failed"; version: string; message: string };

const settingsFile = () => join(app.getPath("userData"), "settings.json");
let settings: Settings = { askedAboutLogin: false, keepAwake: false, notifications: true, previews: true, usage: true };
let availableUpdate: Release | undefined;
let updateState: UpdateState = { phase: "idle" };
/** The installer that finished downloading, ready to run when LANDrop restarts. */
let downloadedInstaller: string | undefined;
let downloadAbort: AbortController | undefined;
let tray: Tray | undefined;
let qrWindow: BrowserWindow | undefined;
let chatWindow: BrowserWindow | undefined;
let awakeBlocker: number | undefined;

// Settings and the chat window's storage live in "Application Support/LANDrop", not under the package's name.
// A development build gets its own, so it doesn't share settings or the single-instance lock with the installed app.
// The menu and dialogs use this name; without it Electron falls back to the package name, "@landrop/desktop".
app.setName("LANDrop");
app.setPath("userData", join(app.getPath("appData"), app.isPackaged ? "LANDrop" : "LANDrop Dev"));

// Windows shows toasts under this name; without it they appear as "electron.app.LANDrop".
if (process.platform === "win32") app.setAppUserModelId("app.landrop.desktop");

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  // Opening LANDrop again (from Finder or Launchpad) brings up the QR code.
  app.on("second-instance", () => openChat());
  // Closing windows leaves LANDrop running in the menu bar.
  app.on("window-all-closed", () => {});
  app.whenReady().then(start, (err) => fail(err));
}

async function start() {
  try {
    settings = { ...settings, ...JSON.parse(readFileSync(settingsFile(), "utf8")) };
  } catch {
    // First run: defaults.
  }

  let server: Awaited<ReturnType<typeof startHost>>;
  try {
    server = await startHost({
      dataDir: DATA_DIR,
      port: PORT,
      webDir: existsSync(join(WEB_DIR, "index.html")) ? WEB_DIR : undefined,
      onMessage: notifyMessage,
      onFeedback: async (feedback) => {
        if (!app.isPackaged && !process.env.LANDROP_FEEDBACK_URL) return false;
        return sendFeedback(FEEDBACK_API, {
          ...feedback,
          source: "app",
          install: settings.usage ? settings.installId : undefined,
          version: app.getVersion(),
          os: process.platform,
        });
      },
    });
  } catch (err) {
    if ((err as NodeJS.ErrnoException).code !== "EADDRINUSE") return fail(err);
    dialog.showErrorBox(
      "LANDrop is already running",
      `Another copy of LANDrop (perhaps started from Terminal) is using port ${PORT}. Quit it, then open LANDrop again.`,
    );
    return app.exit(1);
  }
  app.on("will-quit", () => void server.close());

  app.setAboutPanelOptions({
    applicationName: "LANDrop",
    applicationVersion: app.getVersion(),
    version: "",
    copyright: "© 2026 LANDrop",
    credits: "Share messages and files with every device on your Wi-Fi.",
  });
  // Rebuilt on focus, so its checkboxes match changes made from the menu bar icon.
  app.on("browser-window-focus", () => Menu.setApplicationMenu(appMenu()));
  Menu.setApplicationMenu(appMenu());
  // Only the chat window's settings page may read or change these.
  const notificationSettings = () => ({ notifications: settings.notifications, previews: settings.previews });
  ipcMain.handle("notifications:get", (event) => (event.sender === chatWindow?.webContents ? notificationSettings() : undefined));
  ipcMain.handle("notifications:set", (event, change: { notifications?: unknown; previews?: unknown }) => {
    if (event.sender !== chatWindow?.webContents) return undefined;
    if (typeof change?.notifications === "boolean") settings.notifications = change.notifications;
    if (typeof change?.previews === "boolean") settings.previews = change.previews;
    saveSettings();
    return notificationSettings();
  });
  // The chat window shows update progress in its header and asks to restart; nothing else may.
  const fromChat = (event: Electron.IpcMainInvokeEvent) => event.sender === chatWindow?.webContents;
  ipcMain.handle("update:get", (event) => (fromChat(event) ? updateState : undefined));
  ipcMain.handle("update:install", (event) => {
    if (!fromChat(event)) return;
    if (MOCK_UPDATE) return mockUpdate(0);
    void installDownloadedUpdate();
  });
  ipcMain.handle("update:download", (event) => {
    if (fromChat(event) && MOCK_UPDATE) mockUpdate(1);
  });
  if (MOCK_UPDATE) mockUpdate(0);
  ipcMain.handle("app:info", (event) => (fromChat(event) ? { version: app.getVersion(), previous: settings.lastRunVersion, system: systemLine() } : undefined));
  ipcMain.handle("app:seen", (event) => {
    if (!fromChat(event)) return;
    settings.lastRunVersion = app.getVersion();
    saveSettings();
  });
  // A first install has nothing to compare with, so there is nothing new to explain.
  if (!settings.lastRunVersion) {
    settings.lastRunVersion = app.getVersion();
    saveSettings();
  }
  ipcMain.handle("qr:save", async (event) => {
    if (!qrWindow || event.sender !== qrWindow.webContents || !joinUrls(PORT)[0]) return;
    const { filePath } = await dialog.showSaveDialog(qrWindow, {
      defaultPath: join(app.getPath("downloads"), "Join LANDrop.png"),
      filters: [{ name: "PNG image", extensions: ["png"] }],
    });
    if (filePath) await writeFile(filePath, await qrImage(joinUrls(PORT)[0]));
  });
  ipcMain.handle("qr:share", async (event) => {
    // The share sheet only exists on macOS; the QR page doesn't offer the button elsewhere.
    if (!MAC) return;
    const url = joinUrls(PORT)[0];
    if (!qrWindow || event.sender !== qrWindow.webContents || !url) return;
    // Shared as a file, so apps like Messages and AirDrop receive the image itself.
    const file = join(tmpdir(), "Join LANDrop.png");
    await writeFile(file, await qrImage(url));
    new ShareMenu({ filePaths: [file], texts: [`Join LANDrop on our Wi-Fi: ${url}`] }).popup({ window: qrWindow });
  });

  tray = new Tray(ICON);
  tray.setToolTip("LANDrop");
  // Built on every click, so the address and checkboxes are always current.
  const popUp = () => tray?.popUpContextMenu(menu());
  tray.on("click", popUp);
  tray.on("right-click", popUp);

  powerMonitor.on("on-ac", updateKeepAwake);
  powerMonitor.on("on-battery", updateKeepAwake);
  updateKeepAwake();

  void checkForUpdates({ quiet: true });
  setInterval(() => void checkForUpdates({ quiet: true }), UPDATE_CHECK_MS).unref();
  // A minute after start, so it never competes with opening, then about once a day while LANDrop stays open.
  setTimeout(() => void reportUsage(), 60_000).unref();
  setInterval(() => void reportUsage(), 24 * 60 * 60 * 1000).unref();

  if (app.isPackaged && !settings.askedAboutLogin) await askAboutLogin();
  // Started by the Mac at login: stay quietly in the menu bar or tray.
  if (!app.getLoginItemSettings().wasOpenedAtLogin) openChat();
}

function menu(): Menu {
  const urls = joinUrls(PORT);
  return Menu.buildFromTemplate([
    {
      label: urls.length ? `Running at ${urls[0].replace("http://", "")}` : "Not connected to a network",
      enabled: false,
    },
    ...quickActions(),
    { type: "separator" },
    ...optionItems(),
    { type: "separator" },
    ...updateMenuItems(),
    { label: "About LANDrop", click: () => app.showAboutPanel() },
    { label: "Check for Updates…", click: () => void checkForUpdates() },
    { type: "separator" },
    { label: "Quit LANDrop", click: () => app.quit() },
  ]);
}

function quickActions(): MenuItemConstructorOptions[] {
  return [
    { label: "Open LANDrop", accelerator: "CmdOrCtrl+O", click: openChat },
    { label: "Show QR Code to Join…", accelerator: "CmdOrCtrl+J", click: () => void showQr() },
    {
      label: "Copy Join Address",
      accelerator: "CmdOrCtrl+Shift+C",
      enabled: joinUrls(PORT).length > 0,
      click: () => clipboard.writeText(joinUrls(PORT)[0]),
    },
  ];
}

function optionItems(): MenuItemConstructorOptions[] {
  return [
    {
      label: "Start at Login",
      type: "checkbox",
      checked: app.getLoginItemSettings().openAtLogin,
      // Only the installed app can be a login item; a development build would register Electron itself.
      enabled: app.isPackaged,
      click: (item) => app.setLoginItemSettings({ openAtLogin: item.checked }),
    },
    {
      label: "Notify Me About New Messages",
      type: "checkbox",
      checked: settings.notifications,
      click: (item) => {
        settings.notifications = item.checked;
        saveSettings();
      },
    },
    {
      label: "Show Message Text in Notifications",
      type: "checkbox",
      checked: settings.previews,
      enabled: settings.notifications,
      click: (item) => {
        settings.previews = item.checked;
        saveSettings();
      },
    },
    { type: "separator" },
    {
      label: "Share Anonymous Usage Statistics",
      type: "checkbox",
      checked: settings.usage,
      click: (item) => {
        settings.usage = item.checked;
        saveSettings();
      },
    },
    { label: "What Is Shared…", click: () => void shell.openExternal(`${WEBSITE}/privacy.html`) },
    { type: "separator" },
    {
      label: `Keep ${COMPUTER === "Mac" ? "Mac" : "Computer"} Awake While Plugged In`,
      type: "checkbox",
      checked: settings.keepAwake,
      click: (item) => {
        settings.keepAwake = item.checked;
        saveSettings();
        updateKeepAwake();
      },
    },
  ];
}

/** The menu at the top of the screen, shown while a LANDrop window is open. */
function appMenu(): Menu {
  return Menu.buildFromTemplate([
    {
      label: "LANDrop",
      submenu: [
        { label: "About LANDrop", click: () => app.showAboutPanel() },
        { label: "Check for Updates…", click: () => void checkForUpdates() },
        { type: "separator" },
        ...optionItems(),
        { type: "separator" },
        ...(MAC ? ([{ role: "hide" }, { role: "hideOthers" }, { role: "unhide" }, { type: "separator" }] as const) : []),
        { label: "Quit LANDrop", accelerator: "CmdOrCtrl+Q", click: () => app.quit() },
      ],
    },
    { label: "File", submenu: [...quickActions(), { type: "separator" }, { role: "close" }] },
    { role: "editMenu" },
    {
      label: "View",
      submenu: [
        { role: "reload" },
        ...(app.isPackaged ? [] : [{ role: "toggleDevTools" } as const]),
        { type: "separator" },
        { role: "resetZoom" },
        { role: "zoomIn" },
        { role: "zoomOut" },
        { type: "separator" },
        { role: "togglefullscreen" },
      ],
    },
    { role: "windowMenu" },
    {
      role: "help",
      submenu: [
        { label: "LANDrop Website", click: () => void shell.openExternal(WEBSITE) },
        { label: "Release Notes", click: () => void shell.openExternal(`https://github.com/${REPO}/releases`) },
      ],
    },
  ]);
}

/**
 * LANDrop lives in the menu bar, with no Dock icon or app menu. While one of its windows is open it
 * becomes a regular app, so the window can be found with Cmd-Tab and the menu at the top of the screen.
 */
function trackWindow(window: BrowserWindow) {
  void app.dock?.show();
  window.on("closed", () => {
    if (BrowserWindow.getAllWindows().length === 0) app.dock?.hide();
  });
}

/** Tells the user a message arrived, unless they're already looking at LANDrop. */
function notifyMessage(event: Parameters<typeof describeMessage>[0]) {
  if (!settings.notifications || !Notification.isSupported() || chatWindow?.isFocused()) return;
  const { title, body } = describeMessage(event, settings.previews);
  const notification = new Notification({ title, body });
  notification.on("click", openChat);
  notification.show();
}

/**
 * Asks GitHub for the latest release. A manual check always answers; the background one stays quiet
 * unless there is something new it hasn't announced yet. LANDrop itself never needs the internet.
 */
async function checkForUpdates({ quiet = false } = {}) {
  let latest: Release;
  try {
    const response = await fetch(RELEASES_URL, {
      headers: { Accept: "application/vnd.github+json" },
      signal: AbortSignal.timeout(10_000),
    });
    if (!response.ok) throw new Error(`GitHub answered ${response.status}`);
    latest = releaseFrom((await response.json()) as Parameters<typeof releaseFrom>[0]);
  } catch {
    if (quiet) return;
    await dialog.showMessageBox({
      type: "warning",
      message: "Couldn't check for updates",
      detail: "Checking needs an internet connection. LANDrop itself keeps working on your Wi-Fi without one.",
    });
    return;
  }
  if (!isNewer(latest.version, app.getVersion())) {
    availableUpdate = undefined;
    if (!quiet) await dialog.showMessageBox({ message: "LANDrop is up to date", detail: `You have the latest version, ${app.getVersion()}.` });
    return;
  }
  availableUpdate = latest;
  if (!quiet) return showUpdate(latest);
  if (settings.announcedVersion === latest.version) return;
  settings.announcedVersion = latest.version;
  saveSettings();
  if (!Notification.isSupported()) return void showUpdate(latest);
  const notification = new Notification({ title: `LANDrop ${latest.version} is available`, body: "Click to see what's new." });
  notification.on("click", () => void showUpdate(latest));
  notification.show();
}

/** Preview only: LANDROP_MOCK_UPDATE=1 walks the header through offered, downloading and ready; Restart starts over. */
const MOCK_UPDATE = process.env.LANDROP_MOCK_UPDATE === "1";
let mockTimer: NodeJS.Timeout | undefined;
function mockUpdate(step: 0 | 1) {
  const version = "0.2.5";
  const total = 133_000_000;
  clearInterval(mockTimer);
  if (step === 0) return setUpdateState({ phase: "available", version });
  let received = 0;
  setUpdateState({ phase: "downloading", version, received, total });
  mockTimer = setInterval(() => {
    received = Math.min(total, received + total / 40);
    setUpdateState(received < total ? { phase: "downloading", version, received, total } : { phase: "ready", version });
    if (received >= total) clearInterval(mockTimer);
  }, 250);
}

/** Sends today's anonymous usage ping, unless it's turned off or this is a development build. */
/** This computer as shown to the person sending feedback, for example "macOS 15.2 (Apple silicon)". */
function systemLine(): string {
  const name = MAC ? "macOS" : process.platform === "win32" ? "Windows" : "Linux";
  const chip = process.arch === "arm64" ? (MAC ? "Apple silicon" : "ARM") : MAC ? "Intel" : "64-bit";
  return `${name} ${process.getSystemVersion()} (${chip})`;
}

async function reportUsage() {
  if (!settings.usage || (!app.isPackaged && !process.env.LANDROP_USAGE_URL)) return;
  if (!settings.installId) {
    settings.installId = randomUUID();
    saveSettings();
  }
  const counts = (await fetch(`http://localhost:${PORT}${routes.usage}`)
    .then((r) => (r.ok ? r.json() : undefined))
    .catch(() => undefined)) as { devices?: number; messages?: number; files?: number; platforms?: Partial<UsagePing["platforms"]> } | undefined;
  await sendUsagePing(USAGE_URL, {
    id: settings.installId,
    version: app.getVersion(),
    os: process.platform,
    arch: process.arch,
    guests: counts?.devices ?? 0,
    messages: counts?.messages ?? 0,
    files: counts?.files ?? 0,
    platforms: {
      ios: counts?.platforms?.ios ?? 0,
      android: counts?.platforms?.android ?? 0,
      desktop: counts?.platforms?.desktop ?? 0,
      other: counts?.platforms?.other ?? 0,
    },
  });
}

/** The menu entry for an update: what's new, progress while downloading, or restart once it's here. */
function updateMenuItems(): MenuItemConstructorOptions[] {
  if (updateState.phase === "downloading") {
    const percent = updateState.total ? Math.round((updateState.received / updateState.total) * 100) : 0;
    return [{ label: `Downloading LANDrop ${updateState.version}… ${percent}%`, enabled: false }];
  }
  if (updateState.phase === "ready") {
    return [{ label: `Restart to Update to LANDrop ${updateState.version}…`, click: () => void installDownloadedUpdate() }];
  }
  return availableUpdate ? [{ label: `Update Available: LANDrop ${availableUpdate.version}…`, click: () => void showUpdate(availableUpdate!) }] : [];
}

function setUpdateState(next: UpdateState) {
  updateState = next;
  chatWindow?.webContents.send("update:state", next);
  tray?.setToolTip(next.phase === "downloading" ? `LANDrop: downloading ${next.version}` : "LANDrop");
}

/** Shows what's new in a release and offers to download and install it right here. */
async function showUpdate(release: Release) {
  if (updateState.phase === "downloading") return openChat();
  if (updateState.phase === "ready") return void installDownloadedUpdate();
  const { response } = await dialog.showMessageBox({
    message: `LANDrop ${release.version} is available`,
    detail: [
      `You have ${app.getVersion()}.`,
      ...(release.highlights.length ? ["", "What's new:", ...release.highlights.map((line) => `•  ${line}`)] : []),
      "",
      release.installerUrl
        ? "LANDrop downloads it here, then restarts into the new version."
        : "This release has no installer for this computer yet; the release page opens instead.",
    ].join("\n"),
    buttons: [release.installerUrl ? "Download and Install" : "Open Release Page", "Later"],
    defaultId: 0,
    cancelId: 1,
  });
  if (response !== 0) return;
  if (!release.installerUrl) return void shell.openExternal(release.url);
  void downloadUpdate(release, release.installerUrl);
}

async function downloadUpdate(release: Release, installerUrl: string) {
  downloadAbort = new AbortController();
  openChat();
  setUpdateState({ phase: "downloading", version: release.version, received: 0, total: 0 });
  try {
    downloadedInstaller = await downloadInstaller(
      installerUrl,
      checksumOf(release.installerDigest),
      (received, total) => setUpdateState({ phase: "downloading", version: release.version, received, total }),
      downloadAbort.signal,
    );
    setUpdateState({ phase: "ready", version: release.version });
    new Notification({ title: `LANDrop ${release.version} is ready`, body: "Restart LANDrop to finish updating." }).show();
  } catch (err) {
    setUpdateState({ phase: "failed", version: release.version, message: (err as Error).message });
    const { response } = await dialog.showMessageBox({
      type: "warning",
      message: "Couldn't download the update",
      detail: `${(err as Error).message}. Your current version keeps working.`,
      buttons: ["Try Again", "Open Release Page", "Cancel"],
      defaultId: 0,
      cancelId: 2,
    });
    setUpdateState({ phase: "idle" });
    if (response === 0) void downloadUpdate(release, installerUrl);
    if (response === 1) void shell.openExternal(release.url);
  }
}

/** Quits LANDrop and lets the installer swap in the downloaded version, which then opens. */
async function installDownloadedUpdate() {
  const installer = downloadedInstaller;
  if (updateState.phase !== "ready" || !installer) return;
  // Only the installed app can replace itself; a development build just shows where the file is.
  if (!app.isPackaged) return void shell.showItemInFolder(installer);
  if (MAC) {
    const bundle = runningBundle();
    if (!(await canReplaceInPlace(bundle))) {
      await dialog.showMessageBox({
        message: "Finish the update by hand",
        detail: "LANDrop can't replace itself where it is now. The installer opens next: drag LANDrop into Applications.",
      });
      return void shell.openPath(installer);
    }
    installOnMac(installer, bundle);
  } else {
    installOnWindows(installer);
  }
  app.quit();
}

async function askAboutLogin() {
  const { response } = await dialog.showMessageBox({
    type: "question",
    message: "Start LANDrop when you log in?",
    detail:
      `LANDrop runs quietly in the ${TRAY}, so phones on this Wi-Fi can reach it whenever this ${COMPUTER} is awake. You can change this anytime from the ${TRAY} icon.`,
    buttons: ["Start at Login", "Not Now"],
    defaultId: 0,
    cancelId: 1,
  });
  app.setLoginItemSettings({ openAtLogin: response === 0 });
  settings.askedAboutLogin = true;
  saveSettings();
}

/** Stops idle sleep while on power, if the user asked; a closed lid still sleeps, which neither macOS nor Windows lets apps prevent. */
function updateKeepAwake() {
  const wanted = settings.keepAwake && !powerMonitor.isOnBatteryPower();
  if (wanted && awakeBlocker === undefined) awakeBlocker = powerSaveBlocker.start("prevent-app-suspension");
  if (!wanted && awakeBlocker !== undefined) {
    powerSaveBlocker.stop(awakeBlocker);
    awakeBlocker = undefined;
  }
}

function saveSettings() {
  writeFileSync(settingsFile(), JSON.stringify(settings));
}

async function showQr() {
  if (qrWindow) {
    qrWindow.show();
    app.focus({ steal: true });
    return;
  }
  const urls = joinUrls(PORT);
  const qr = urls[0] && (await QRCode.toDataURL(urls[0], { margin: 1, width: 480, errorCorrectionLevel: "M" }));
  qrWindow = new BrowserWindow({
    width: 340,
    height: 590,
    resizable: false,
    title: "Join LANDrop",
    show: false,
    webPreferences: { preload: join(__dirname, "preload.cjs") },
  });
  qrWindow.on("closed", () => (qrWindow = undefined));
  trackWindow(qrWindow);
  qrWindow.once("ready-to-show", () => {
    qrWindow?.show();
    app.focus({ steal: true });
  });
  await qrWindow.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(qrPage(urls, qr))}`);
}

/**
 * Another computer's LANDrop on this Wi-Fi (Devices → Join) opens in a window of its own; links to
 * other sites open in the browser, not inside LANDrop.
 */
function openLinks(window: BrowserWindow) {
  window.webContents.setWindowOpenHandler(({ url }) => {
    if (isLanDropAddress(url)) openOtherLanDrop(url);
    else if (/^https?:/.test(url) || url.startsWith(LOCAL_NETWORK_SETTINGS)) void shell.openExternal(url);
    return { action: "deny" };
  });
  // Nor may a page take the window itself anywhere but its own LANDrop: a public site would look like
  // LANDrop, and another computer's page must never inherit this window's preload.
  const stayHome = (event: { preventDefault(): void }, url: string) => {
    if (sameOrigin(url, window.webContents.getURL())) return;
    event.preventDefault();
    if (isLanDropAddress(url)) openOtherLanDrop(url);
    else if (/^https?:/.test(url)) void shell.openExternal(url);
  };
  window.webContents.on("will-navigate", (event) => stayHome(event, event.url));
  window.webContents.on("will-redirect", (event) => stayHome(event, event.url));
}

/** System Settings → Privacy & Security → Local Network, which the Devices tab links to when access is off. */
const LOCAL_NETWORK_SETTINGS = "x-apple.systempreferences:com.apple.preference.security?Privacy_LocalNetwork";

function sameOrigin(a: string, b: string): boolean {
  try {
    return new URL(a).origin === new URL(b).origin;
  } catch {
    return false;
  }
}

/** A plain-HTTP address on the local network, the only kind a LANDrop host serves. */
function isLanDropAddress(url: string): boolean {
  try {
    const { protocol, origin } = new URL(url);
    return protocol === "http:" && isAllowedOrigin(origin);
  } catch {
    return false;
  }
}

/** Someone else's LANDrop is a guest page, as on a phone: no preload, so it can't reach this app. */
function openOtherLanDrop(url: string) {
  const window = new BrowserWindow({ width: 1100, height: 760, title: "LANDrop" });
  trackWindow(window);
  openLinks(window);
  void window.loadURL(url);
}

function openChat() {
  if (chatWindow) {
    chatWindow.show();
    app.focus({ steal: true });
    return;
  }
  chatWindow = new BrowserWindow({ width: 1100, height: 760, title: "LANDrop", webPreferences: { preload: join(__dirname, "preload.cjs") } });
  chatWindow.on("closed", () => (chatWindow = undefined));
  trackWindow(chatWindow);
  openLinks(chatWindow);
  void chatWindow.loadURL(`http://localhost:${PORT}/`);
  app.focus({ steal: true });
}

/** The join QR code as a PNG, the same code the QR window shows. */
function qrImage(url: string): Promise<Buffer> {
  return QRCode.toBuffer(url, { margin: 2, width: 960, errorCorrectionLevel: "M" });
}

/** The QR window's page. Addresses are this computer's own IPv4 addresses, so nothing here needs escaping. */
function qrPage(urls: string[], qr: string | undefined): string {
  return `<!doctype html>
<html><head><meta charset="utf-8"><title>Join LANDrop</title>
<style>
  :root { color-scheme: light dark; --muted: #6e6e73; }
  @media (prefers-color-scheme: dark) { :root { --muted: #98989d; } }
  body { margin: 0; padding: 24px 20px; font: 13px -apple-system, system-ui, sans-serif; text-align: center; background: Canvas; color: CanvasText; user-select: none; }
  h1 { font-size: 17px; margin: 0 0 4px; }
  p { color: var(--muted); margin: 4px 0; line-height: 1.4; }
  .qr { margin: 16px auto 12px; width: 240px; height: 240px; padding: 8px; background: #fff; border-radius: 12px; box-sizing: border-box; }
  .qr img { width: 100%; height: 100%; image-rendering: pixelated; }
  .url { font: 13px ui-monospace, monospace; color: CanvasText; user-select: text; }
  .help { margin-top: 16px; font-size: 12px; }
  .actions { display: flex; gap: 8px; justify-content: center; margin: 14px 0 4px; }
  .actions button { font: inherit; padding: 6px 14px; border-radius: 7px; border: 1px solid color-mix(in srgb, CanvasText 20%, transparent); background: Canvas; color: CanvasText; }
  .actions button:active { opacity: .7; }
</style></head><body>
  <h1>Join LANDrop</h1>
  ${
    qr
      ? `<p>Scan with a phone camera. It must be on the same Wi-Fi as this ${COMPUTER}.</p>
  <div class="qr"><img src="${qr}" alt="QR code for ${urls[0]}"></div>
  ${urls.map((u) => `<p class="url">${u.replace("http://", "")}</p>`).join("")}
  <div class="actions">
    <button onclick="window.landrop.saveQr()">Save Image…</button>
    ${MAC ? '<button onclick="window.landrop.shareQr()">Share…</button>' : ""}
  </div>
  <p class="help">Can't open it on Android? In Chrome, turn off Settings → Privacy and security → Always use secure connections.</p>`
      : `<p>This ${COMPUTER} isn't connected to a network. Join a Wi-Fi network, then open this again.</p>`
  }
  <p class="help">LANDrop keeps running in the ${TRAY} when you close this window.</p>
</body></html>`;
}

function fail(err: unknown) {
  dialog.showErrorBox("LANDrop couldn't start", err instanceof Error ? err.message : String(err));
  app.exit(1);
}
