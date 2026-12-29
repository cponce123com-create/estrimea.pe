/** Lector mínimo de mensajes protobuf: solo lo que necesita el chat de TikTok. Igual que Proto.kt en la app. */
export class Proto {
  constructor(datos, pos = 0, fin = datos.length) { this.d = datos; this.pos = pos; this.fin = fin; this.campo = 0; this.tipo = 0; }

  /** Avanza al siguiente campo. Devuelve false cuando ya no hay más. */
  sigue() {
    if (this.pos >= this.fin) return false;
    const clave = Number(this.#varint() & 0xffffffffn);
    this.campo = clave >>> 3; this.tipo = clave & 7;
    return true;
  }
  /** Entero grande: los números de sala y de cuenta no caben en un número normal. */
  grande() { if (this.tipo !== 0) { this.salta(); return 0n; } return this.#varint(); }
  numero() { return Number(BigInt.asIntN(64, this.grande())); }
  texto() { const t = this.#tramo(); return t ? this.d.toString('utf8', t[0], t[1]) : ''; }
  bytes() { const t = this.#tramo(); return t ? this.d.subarray(t[0], t[1]) : Buffer.alloc(0); }
  mensaje() { const t = this.#tramo(); return t ? new Proto(this.d, t[0], t[1]) : new Proto(Buffer.alloc(0)); }
  salta() {
    switch (this.tipo) {
      case 0: this.#varint(); break;
      case 1: this.#avanza(8); break;
      case 2: this.#avanza(Number(this.#varint())); break;
      case 5: this.#avanza(4); break;
      default: throw new Error('Dato desconocido del chat');
    }
  }
  #tramo() {
    if (this.tipo !== 2) { this.salta(); return null; }
    const largo = Number(this.#varint()), desde = this.pos;
    this.#avanza(largo);
    return [desde, this.pos];
  }
  #avanza(n) { if (n < 0 || n > this.fin - this.pos) throw new Error('Mensaje incompleto'); this.pos += n; }
  #varint() {
    let r = 0n, giro = 0n;
    while (giro < 64n) {
      if (this.pos >= this.fin) throw new Error('Mensaje incompleto');
      const b = this.d[this.pos++];
      r |= BigInt(b & 0x7f) << giro;
      if (!(b & 0x80)) return BigInt.asUintN(64, r);
      giro += 7n;
    }
    throw new Error('Número inválido');
  }
}

/** Escritor mínimo de protobuf. */
export class Escribe {
  #p = [];
  #varint(v) { v = BigInt.asUintN(64, BigInt(v)); while (v > 0x7fn) { this.#p.push(Number(v & 0x7fn) | 0x80); v >>= 7n; } this.#p.push(Number(v)); }
  numero(campo, v) { this.#varint(campo << 3); this.#varint(v); return this; }
  texto(campo, v) { return this.bytes(campo, Buffer.from(v, 'utf8')); }
  bytes(campo, v) { this.#varint((campo << 3) | 2); this.#varint(v.length); for (const b of v) this.#p.push(b); return this; }
  listo() { return Buffer.from(this.#p); }
}
