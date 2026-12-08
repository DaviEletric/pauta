const { app, BrowserWindow, shell, Menu, session } = require('electron');
const path = require('path');

function createWindow() {
  const win = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 760,
    minHeight: 500,
    title: 'Pauta',
    backgroundColor: '#ffffff',
    autoHideMenuBar: true,
    icon: path.join(__dirname, 'app', 'icon.png'),
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      spellcheck: true,
    },
  });
  Menu.setApplicationMenu(null);
  win.loadFile(path.join(__dirname, 'app', 'index.html'));
  // links externos abrem no navegador
  win.webContents.setWindowOpenHandler(({ url }) => {
    // vídeos do YouTube abrem numa janela do próprio Pauta
    if (/^https:\/\/(www\.|m\.)?(youtube\.com|youtu\.be)\//.test(url)) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: { width: 1100, height: 680, autoHideMenuBar: true, title: 'Vídeo — Pauta', backgroundColor: '#000000', icon: path.join(__dirname, 'app', 'icon.png') },
      };
    }
    if (/^https?:/.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  win.webContents.on('before-input-event', (e, input) => {
    if (input.type === 'keyDown' && input.key === 'F12') win.webContents.toggleDevTools();
    if (input.type === 'keyDown' && input.control && input.key === '0') win.webContents.setZoomLevel(0);
    if (input.type === 'keyDown' && input.control && (input.key === '=' || input.key === '+')) win.webContents.setZoomLevel(win.webContents.getZoomLevel() + 0.5);
    if (input.type === 'keyDown' && input.control && input.key === '-') win.webContents.setZoomLevel(win.webContents.getZoomLevel() - 0.5);
  });
}

const single = app.requestSingleInstanceLock();
if (!single) {
  app.quit();
} else {
  app.on('second-instance', () => {
    const w = BrowserWindow.getAllWindows()[0];
    if (w) { if (w.isMinimized()) w.restore(); w.focus(); }
  });
  app.whenReady().then(() => {
    // O player do YouTube recusa vídeos sem "Referer" (erro 153). Como o app é aberto
    // de um arquivo local, enviamos um Referer próprio para os endereços do YouTube.
    session.defaultSession.webRequest.onBeforeSendHeaders(
      { urls: ['https://www.youtube-nocookie.com/*', 'https://www.youtube.com/*', 'https://*.googlevideo.com/*'] },
      (d, cb) => {
        if (!d.requestHeaders.Referer || d.requestHeaders.Referer.startsWith('file:')) d.requestHeaders.Referer = 'https://pauta.app/';
        cb({ requestHeaders: d.requestHeaders });
      },
    );
    createWindow();
  });
  app.on('window-all-closed', () => app.quit());
}
