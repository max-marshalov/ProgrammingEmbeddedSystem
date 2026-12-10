'use strict';
const fs = require('node:fs/promises');
const path = require('node:path');

async function directories(parent, prefix) {
    try {
        return (await fs.readdir(parent, {withFileTypes: true}))
            .filter(entry => entry.isDirectory() && entry.name.startsWith(prefix))
            .map(entry => path.join(parent, entry.name))
            .sort((a, b) => b.localeCompare(a, 'en', {numeric: true}));
    } catch (error) {
        if (error.code === 'ENOENT' || error.code === 'ENOTDIR') return [];
        throw error;
    }
}

async function isFile(filename) {
    try { return (await fs.stat(filename)).isFile(); }
    catch (error) {
        if (error.code === 'ENOENT' || error.code === 'ENOTDIR') return false;
        throw error;
    }
}

async function findCubeOpenOcd(root) {
    for (const ide of await directories(root, 'STM32CubeIDE_')) {
        const plugins = path.join(ide, 'STM32CubeIDE', 'plugins');
        for (const plugin of await directories(plugins, 'com.st.stm32cube.ide.mcu.externaltools.openocd.win32_')) {
            const exe = path.join(plugin, 'tools', 'bin', 'openocd.exe');
            if (await isFile(exe)) return exe;
        }
    }
}

async function openOcdExecutable(configured, cwd) {
    if (configured && path.basename(configured) !== configured) return path.resolve(cwd, configured);
    if (process.platform !== 'win32') return configured || 'openocd';
    const name = configured || 'openocd';
    const filename = path.extname(name) ? name : name + '.exe';
    for (const directory of (process.env.PATH || '').split(path.delimiter).filter(Boolean)) {
        const exe = path.resolve(cwd, directory.replace(/^"|"$/g, ''), filename);
        if (await isFile(exe)) return exe;
    }
    if (configured) return configured;
    const cube = await findCubeOpenOcd(path.join((process.env.SystemDrive || 'C:') + path.sep, 'ST'));
    if (cube) return cube;
    throw Error('OpenOCD was not found. Set Luch Debug: Openocd Path to openocd.exe.');
}

async function cubeSvd(executable, device) {
    if (device !== 'STM32F407VG') return;
    const plugin=path.resolve(path.dirname(executable),'../..');
    if (!path.basename(plugin).startsWith('com.st.stm32cube.ide.mcu.externaltools.openocd.')) return;
    for (const product of await directories(path.dirname(plugin),'com.st.stm32cube.ide.mcu.productdb.debug_')) {
        const svd=path.join(product,'resources','cmsis','STMicroelectronics_CMSIS_SVD','STM32F407.svd');
        if (await isFile(svd)) return svd;
    }
}
module.exports = {openOcdExecutable, findCubeOpenOcd, cubeSvd};
