/**
 * Arma la carpeta de Estrimea PC para Windows. Se ejecuta en Linux o en GitHub Actions, con la misma versión de Node que lleva el programa:
 *   npm install && node armar.mjs CARPETA_DE_LA_RAMA_modelo-voz
 * Necesita ffmpeg y npm. Deja todo en salida/Estrimea PC.
 */
import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { execFileSync as corre } from 'node:child_process';
import { build } from 'esbuild';
import { NtExecutable, NtExecutableResource } from 'pe-library';
import { Data, Resource } from 'resedit';

const NODE = '22.24.0', SHERPA = '2.0.4';
const HUELLAS = JSON.parse(fs.readFileSync('huellas.json', 'utf8'));
const modelo = process.argv[2];
if (!modelo) throw new Error('Falta la carpeta de la rama modelo-voz.');
if (process.versions.node !== NODE) throw new Error(`Usa Node ${NODE}: el programa se arma con la misma versión que lleva dentro.`);

const T = 'salida/taller', S = 'salida/Estrimea PC', P = path.join(S, 'programa'), APP = '../app/src/main/assets';
fs.rmSync('salida', { recursive: true, force: true });
for (const d of ['web', 'efectos', 'letras', 'motor', 'voces']) fs.mkdirSync(path.join(P, d), { recursive: true });
fs.mkdirSync(T, { recursive: true });

/** Copia un archivo solo si es exactamente el que se probó. */
function copia(de, a, clave = path.basename(a)) {
  const h = createHash('sha256').update(fs.readFileSync(de)).digest('hex');
  if (process.env.ANOTA_HUELLAS) HUELLAS[clave] = h; else if (HUELLAS[clave] !== h) throw new Error(`La huella de ${clave} no coincide. No se usa.`);
  fs.copyFileSync(de, a);
}
function paquete(nombre, version) {
  const d = path.join(T, nombre); fs.mkdirSync(d);
  const f = corre('npm', ['pack', `${nombre}@${version}`, '--silent', '--pack-destination', T]).toString().trim().split('\n').at(-1);
  corre('tar', ['xzf', path.join(T, f), '-C', d]);
  return path.join(d, 'package');
}

console.log('Programa');
await build({ entryPoints: ['src/principal.js'], bundle: true, platform: 'node', format: 'cjs', target: 'node22', outfile: `${T}/principal.cjs`, logLevel: 'warning' });
fs.writeFileSync(`${T}/sea.json`, JSON.stringify({ main: `${T}/principal.cjs`, output: `${T}/sea.blob`, disableExperimentalSEAWarning: true }));
corre(process.execPath, ['--experimental-sea-config', `${T}/sea.json`], { stdio: 'inherit' });
copia(path.join(paquete('node-win-x64', NODE), 'bin/node.exe'), `${T}/node.exe`);

// La firma de Node deja de valer al cambiar el archivo: se quita, y se pone el nombre y el icono de Estrimea.
const exe = NtExecutable.from(fs.readFileSync(`${T}/node.exe`), { ignoreCert: true }), rec = NtExecutableResource.from(exe);
for (const n of [16, 32, 48, 256]) corre('convert', ['-background', 'none', '-density', '600', 'web/icono.svg', '-resize', `${n}x${n}`, `${T}/i${n}.png`]);
corre('convert', [16, 32, 48, 256].map((n) => `${T}/i${n}.png`).concat(`${T}/i.ico`));
const grupo = Resource.IconGroupEntry.fromEntries(rec.entries)[0];
Resource.IconGroupEntry.replaceIconsForResource(rec.entries, grupo.id, grupo.lang, Data.IconFile.from(fs.readFileSync(`${T}/i.ico`)).icons.map((i) => i.data));
const v = Resource.VersionInfo.fromEntries(rec.entries)[0], { version } = JSON.parse(fs.readFileSync('package.json', 'utf8'));
v.setFileVersion(version); v.setProductVersion(version);
v.setStringValues(v.getAllLanguagesForStringValues()[0], { ProductName: 'Estrimea PC', FileDescription: 'Estrimea PC', InternalName: 'Estrimea PC', OriginalFilename: 'Estrimea PC.exe', CompanyName: 'Estrimea' });
v.outputToResourceEntries(rec.entries);
// Así lleva Node un programa dentro: un recurso con este nombre y una marca encendida en el propio archivo.
const blob = fs.readFileSync(`${T}/sea.blob`);
rec.entries.push({ type: 10, id: 'NODE_SEA_BLOB', lang: 1033, codepage: 0, bin: blob.buffer.slice(blob.byteOffset, blob.byteOffset + blob.length) });
rec.outputResource(exe);
const listo = Buffer.from(exe.generate()), marca = Buffer.from('NODE_SEA_FUSE_fce680ab2cc467b6e072b8b5df1996b2:0'), lugar = listo.indexOf(marca);
if (lugar < 0 || listo.indexOf(marca, lugar + 1) >= 0) throw new Error('No se encontró la marca de Node.');
listo[lugar + marca.length - 1] = 0x31;
fs.writeFileSync(path.join(S, 'Estrimea PC.exe'), listo);

console.log('Voces');
const s = paquete('sherpa-onnx-win-x64', SHERPA);
for (const n of ['sherpa-onnx.node', 'sherpa-onnx-c-api.dll', 'onnxruntime.dll', 'onnxruntime_providers_shared.dll']) copia(path.join(s, n), path.join(P, 'motor', n));
for (const n of ['decoder.int8.onnx', 'lm_flow.int8.onnx', 'lm_main.int8.onnx', 'text_conditioner.onnx', 'token_scores.json', 'vocab.json']) copia(path.join(modelo, 'es', n), path.join(P, 'voces', n));
fs.cpSync(path.join(APP, 'voces'), path.join(P, 'voces'), { recursive: true, filter: (f) => fs.statSync(f).isDirectory() || /voz_\d\.bin$|encoder\.onnx$/.test(f) });

console.log('Pantallas y sonidos');
fs.cpSync('web', path.join(P, 'web'), { recursive: true });
fs.cpSync(path.join(APP, 'letras'), path.join(P, 'letras'), { recursive: true });
fs.copyFileSync(path.join(APP, 'efectos/lista.txt'), path.join(P, 'efectos/lista.txt'));
// El navegador de OBS no siempre abre M4A; OGG, sí.
for (const f of fs.readdirSync(path.join(APP, 'efectos')).filter((n) => n.endsWith('.m4a'))) corre('ffmpeg', ['-v', 'error', '-y', '-i', path.join(APP, 'efectos', f), '-c:a', 'libvorbis', '-q:a', '5', path.join(P, 'efectos', f.replace('.m4a', '.ogg'))]);
fs.writeFileSync(path.join(S, 'LEEME.txt'), fs.readFileSync('LEEME.txt', 'utf8').replace(/\r?\n/g, '\r\n'));
if (process.env.ANOTA_HUELLAS) fs.writeFileSync('huellas.json', JSON.stringify(HUELLAS, null, 1) + '\n');
fs.rmSync(T, { recursive: true });
console.log('Listo:', S);
