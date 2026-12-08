'use strict';
const { app, BrowserWindow, Menu, shell } = require('electron');
const path = require('path');
const { createPulslyServer } = require('../server/index.js');

let win = null;
let studioWin = null;

function listenOn(server, port) {
  return new Promise((resolve, reject) => {
    const onError = (err) => { server.removeListener('error', onError); reject(err); };
    server.once('error', onError);
    server.listen(port, '0.0.0.0', () => {
      server.removeListener('error', onError);
      resolve(server.address().port);
    });
  });
}

async function startServer() {
  const { server } = createPulslyServer({
    port: 0,
    dataDir: path.join(app.getPath('userData'), 'data')
  });
  try {
    return await listenOn(server, Number(process.env.PULSLY_PORT) || 3000);
  } catch (e) {
    return await listenOn(server, 0);
  }
}

async function createWindow(url) {
  win = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 900,
    minHeight: 600,
    title: 'Pulsly',
    backgroundColor: '#12101f',
    autoHideMenuBar: true,
    webPreferences: { contextIsolation: true }
  });
  win.loadURL(url);
}

function buildMenu(url, studioUrl) {
  const template = [
    {
      label: 'Pulsly',
      submenu: [
        {
          label: 'Jouer',
          click: () => (win ? win.loadURL(url) : createWindow(url))
        },
        {
          label: 'Studio (PC)',
          click: () => {
            if (studioWin && !studioWin.isDestroyed()) return studioWin.focus();
            studioWin = new BrowserWindow({
              width: 1280, height: 860, title: 'Pulsly Studio',
              backgroundColor: '#12101f', autoHideMenuBar: true,
              webPreferences: { contextIsolation: true }
            });
            studioWin.loadURL(studioUrl);
          }
        },
        { type: 'separator' },
        {
          label: 'Mon adresse IP locale (partager avec tes amis)',
          click: () => {
            const os = require('os');
            const nets = os.networkInterfaces();
            let ip = '127.0.0.1';
            for (const list of Object.values(nets)) {
              for (const n of list || []) {
                if (n.family === 'IPv4' && !n.internal) { ip = n.address; break; }
              }
            }
            shell.openExternal ? require('electron').dialog.showMessageBox({
              type: 'info',
              title: 'Partager Pulsly',
              message: `Les amis peuvent se connecter avec : http://${ip}:${portRef}`,
              detail: 'Ils doivent être sur le même réseau (ou tu peux exposer ton serveur toi-même).'
            }) : null;
          }
        },
        { type: 'separator' },
        { role: 'quit', label: 'Quitter' }
      ]
    }
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

let portRef = 3000;

app.whenReady().then(async () => {
  const port = await startServer();
  portRef = port;
  const url = `http://localhost:${port}/`;
  const studioUrl = `http://localhost:${port}/studio/`;
  buildMenu(url, studioUrl);
  await createWindow(url);
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow(url);
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
