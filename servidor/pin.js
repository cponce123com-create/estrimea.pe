import { createHmac } from "node:crypto";

const DIA = 86_400_000;
const LIMA = 5 * 3_600_000; // Perú está siempre a UTC-5

/** Número de la semana. Cambia los lunes a las 00:00 de Lima. */
export function semana(ms) {
  // El 1 de enero de 1970 fue jueves: el primer lunes fue el día 4.
  return Math.floor((ms - LIMA - 4 * DIA) / (7 * DIA));
}

/** Momento en que vence el PIN de esa semana. */
export const vence = (n) => (n + 1) * 7 * DIA + 4 * DIA + LIMA;

/** PIN de 8 números. Sin el secreto no se puede adivinar el de otra semana. [vuelta] sube al pedir uno nuevo. */
export function pin(secreto, n, vuelta) {
  const h = createHmac("sha256", secreto).update(`pin:${n}:${vuelta}`).digest();
  return String(h.readBigUInt64BE(0) % 100_000_000n).padStart(8, "0");
}
