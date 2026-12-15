/* Sun and moon positions and the "when do they line up" search: the app's Astro.java, line for line.
   Sun about 0.01 degrees, moon about 0.1 degrees (Schlyter's low-precision series plus parallax). */
(function (root) {
  'use strict';
  const RAD = Math.PI / 180, DEG = 180 / Math.PI;
  const sind = x => Math.sin(x * RAD), cosd = x => Math.cos(x * RAD);
  const norm360 = x => { x %= 360; return x < 0 ? x + 360 : x; };
  const jd = ms => ms / 86400000 + 2440587.5;
  const STEP_MS = 3 * 60 * 1000, MIN_ALT = -1;

  function bearing(lat1, lon1, lat2, lon2) {
    const p1 = lat1 * RAD, p2 = lat2 * RAD, dl = (lon2 - lon1) * RAD;
    const y = Math.sin(dl) * Math.cos(p2);
    const x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
    return norm360(Math.atan2(y, x) * DEG);
  }
  function distance(lat1, lon1, lat2, lon2) {
    const p1 = lat1 * RAD, p2 = lat2 * RAD, dp = p2 - p1, dl = (lon2 - lon1) * RAD;
    const a = Math.sin(dp / 2) ** 2 + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) ** 2;
    return 6371000 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  }
  function destination(lat, lon, brg, metres) {
    const d = metres / 6371000, th = brg * RAD, p1 = lat * RAD, l1 = lon * RAD;
    const p2 = Math.asin(Math.sin(p1) * Math.cos(d) + Math.cos(p1) * Math.sin(d) * Math.cos(th));
    const l2 = l1 + Math.atan2(Math.sin(th) * Math.sin(d) * Math.cos(p1), Math.cos(d) - Math.sin(p1) * Math.sin(p2));
    return [p2 * DEG, ((l2 * DEG + 540) % 360) - 180];
  }
  const NAMES = ['N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE', 'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW'];
  const compass = b => NAMES[Math.round(norm360(b) / 22.5) % 16];
  const angDiff = (a, b) => { const x = norm360(a - b); return x > 180 ? x - 360 : x; };

  function sunEcliptic(d) {
    const w = 282.9404 + 4.70935e-5 * d, e = 0.016709 - 1.151e-9 * d;
    const M = norm360(356.0470 + 0.9856002585 * d);
    const E = M + DEG * e * sind(M) * (1 + e * cosd(M));
    const xv = cosd(E) - e, yv = Math.sqrt(1 - e * e) * sind(E);
    return [norm360(Math.atan2(yv, xv) * DEG + w), Math.hypot(xv, yv)];
  }
  function moonEcliptic(d) {
    const N = norm360(125.1228 - 0.0529538083 * d), i = 5.1454, w = norm360(318.0634 + 0.1643573223 * d);
    const a = 60.2666, e = 0.054900, Mm = norm360(115.3654 + 13.0649929509 * d);
    let E = Mm + DEG * e * sind(Mm) * (1 + e * cosd(Mm));
    for (let k = 0; k < 5; k++) E = E - (E - DEG * e * sind(E) - Mm) / (1 - e * cosd(E));
    const xv = a * (cosd(E) - e), yv = a * Math.sqrt(1 - e * e) * sind(E);
    const v = Math.atan2(yv, xv) * DEG;
    let r = Math.hypot(xv, yv);
    const vw = v + w;
    const xh = r * (cosd(N) * cosd(vw) - sind(N) * sind(vw) * cosd(i));
    const yh = r * (sind(N) * cosd(vw) + cosd(N) * sind(vw) * cosd(i));
    const zh = r * sind(vw) * sind(i);
    let lon = Math.atan2(yh, xh) * DEG, lat = Math.atan2(zh, Math.hypot(xh, yh)) * DEG;
    const Ms = norm360(356.0470 + 0.9856002585 * d), ws = 282.9404 + 4.70935e-5 * d;
    const Ls = norm360(Ms + ws), Lm = norm360(Mm + w + N), D = Lm - Ls, F = Lm - N;
    lon += -1.274 * sind(Mm - 2 * D) + 0.658 * sind(2 * D) - 0.186 * sind(Ms) - 0.059 * sind(2 * Mm - 2 * D)
      - 0.057 * sind(Mm - 2 * D + Ms) + 0.053 * sind(Mm + 2 * D) + 0.046 * sind(2 * D - Ms) + 0.041 * sind(Mm - Ms)
      - 0.035 * sind(D) - 0.031 * sind(Mm + Ms) - 0.015 * sind(2 * F - 2 * D) + 0.011 * sind(Mm - 4 * D);
    lat += -0.173 * sind(F - 2 * D) - 0.055 * sind(Mm - F - 2 * D) - 0.046 * sind(Mm + F - 2 * D)
      + 0.033 * sind(F + 2 * D) + 0.017 * sind(2 * Mm + F);
    r += -0.58 * cosd(Mm - 2 * D) - 0.46 * cosd(2 * D);
    return [norm360(lon), lat, r];
  }
  function toEquatorial(v, d) {
    const ecl = 23.4393 - 3.563e-7 * d;
    return [v[0], v[1] * cosd(ecl) - v[2] * sind(ecl), v[1] * sind(ecl) + v[2] * cosd(ecl)];
  }
  function horizontal(eq, j, lat, lon) {
    const gmst = norm360(280.46061837 + 360.98564736629 * (j - 2451545.0));
    const th = (gmst + lon) * RAD;
    let X = eq[0] * Math.cos(th) + eq[1] * Math.sin(th);
    const Y = eq[0] * Math.sin(th) - eq[1] * Math.cos(th);
    let Z = eq[2];
    const latGeo = lat - 0.1924 * sind(2 * lat), rho = 0.99833 + 0.00167 * cosd(2 * lat);
    X -= rho * cosd(latGeo);
    Z -= rho * sind(latGeo);
    const south = X * sind(lat) - Z * cosd(lat), up = X * cosd(lat) + Z * sind(lat);
    return [norm360(Math.atan2(Y, south) * DEG + 180), Math.atan2(up, Math.hypot(south, Y)) * DEG];
  }
  function sun(ms, lat, lon) {
    const j = jd(ms), s = sunEcliptic(j - 2451543.5), l = s[0] * RAD;
    const eq = toEquatorial([s[1] * Math.cos(l), s[1] * Math.sin(l), 0], j - 2451543.5).map(x => x * 23454.78);
    return horizontal(eq, j, lat, lon);
  }
  function moon(ms, lat, lon) {
    const j = jd(ms), d = j - 2451543.5, m = moonEcliptic(d), lm = m[0] * RAD, bm = m[1] * RAD;
    const v = [m[2] * Math.cos(bm) * Math.cos(lm), m[2] * Math.cos(bm) * Math.sin(lm), m[2] * Math.sin(bm)];
    return horizontal(toEquatorial(v, d), j, lat, lon);
  }
  function moonLit(ms) {
    const d = jd(ms) - 2451543.5, m = moonEcliptic(d), s = sunEcliptic(d);
    const psi = Math.acos(cosd(m[1]) * cosd(m[0] - s[0]));
    return (1 - Math.cos(psi)) / 2;
  }
  function moonWaxing(ms) {
    const d = jd(ms) - 2451543.5;
    return norm360(moonEcliptic(d)[0] - sunEcliptic(d)[0]) < 180;
  }
  const pos = (isMoon, t, lat, lon) => (isMoon ? moon : sun)(t, lat, lon);
  const diff = (isMoon, t, lat, lon, brg) => angDiff(pos(isMoon, t, lat, lon)[0], brg);

  /** Every lined-up time from start to end, one a day at most, found in chunks so the page never freezes.
      onHit(hit) for each; resolves with the list. cancel() stops it. */
  function search(isMoon, lat, lon, brg, startMs, days, onProgress) {
    let cancelled = false;
    const endMs = startMs + days * 86400000, out = [];
    const promise = new Promise(resolve => {
      let t0 = startMs, d0 = diff(isMoon, t0, lat, lon, brg);
      let t1 = (Math.floor(startMs / STEP_MS) + 1) * STEP_MS;
      function chunk() {
        if (cancelled) return resolve(null);
        const stop = Math.min(endMs, t1 + 20 * 86400000);
        for (; t1 <= stop; t1 += STEP_MS) {
          const d1 = diff(isMoon, t1, lat, lon, brg);
          if (d0 !== d1 && ((d0 <= 0 && d1 > 0) || (d0 >= 0 && d1 < 0)) && Math.abs(d0) < 30 && Math.abs(d1) < 30) {
            let a = t0, b = t1;
            for (let i = 0; i < 18; i++) {
              const mid = Math.floor((a + b) / 2);
              if ((diff(isMoon, mid, lat, lon, brg) <= 0) === (d0 <= 0)) a = mid; else b = mid;
            }
            const t = Math.floor((a + b) / 2), p = pos(isMoon, t, lat, lon);
            if (p[1] >= MIN_ALT && t >= startMs) {
              const n = out.length;
              if (n === 0 || t - out[n - 1].t > 20 * 3600000) {
                out.push({ t, alt: Math.max(p[1], 0), az: p[0], lit: isMoon ? moonLit(t) : 1, setting: pos(isMoon, t + 300000, lat, lon)[1] < p[1] });
              }
            }
          }
          t0 = t1; d0 = d1;
        }
        if (onProgress) onProgress((t1 - startMs) / (endMs - startMs), out);
        if (t1 > endMs) resolve(out); else setTimeout(chunk, 0);
      }
      setTimeout(chunk, 0);
    });
    return { promise, cancel() { cancelled = true; } };
  }

  /** When the body, while up, comes nearest the bearing in the days ahead, and by how much it misses. */
  function nearest(isMoon, lat, lon, brg, startMs, days) {
    const step = 20 * 60000;
    let best = -1, bestAbs = 1e9;
    for (let t = startMs; t <= startMs + days * 86400000; t += step) {
      const p = pos(isMoon, t, lat, lon);
      if (p[1] < 0) continue;
      const d = Math.abs(angDiff(p[0], brg));
      if (d < bestAbs) { bestAbs = d; best = t; }
    }
    if (best < 0) return null;
    for (let t = best - step; t <= best + step; t += 60000) {
      const p = pos(isMoon, t, lat, lon);
      if (p[1] < 0) continue;
      const d = Math.abs(angDiff(p[0], brg));
      if (d < bestAbs) { bestAbs = d; best = t; }
    }
    const p = pos(isMoon, best, lat, lon);
    return { t: best, off: angDiff(p[0], brg), az: p[0], alt: Math.max(0, p[1]) };
  }

  /** The next time after start the body crosses a height, going down or up; -1 when it does not in the hours given. */
  function passes(isMoon, lat, lon, alt, setting, startMs, hours) {
    const end = startMs + hours * 3600000;
    let t0 = startMs, a0 = pos(isMoon, t0, lat, lon)[1] - alt;
    for (let t1 = startMs + STEP_MS; t1 <= end; t1 += STEP_MS) {
      const a1 = pos(isMoon, t1, lat, lon)[1] - alt;
      if (setting ? a0 > 0 && a1 <= 0 : a0 < 0 && a1 >= 0) {
        let a = t0, b = t1;
        for (let i = 0; i < 16; i++) {
          const mid = Math.floor((a + b) / 2);
          if ((pos(isMoon, mid, lat, lon)[1] - alt > 0) === (a0 > 0)) a = mid; else b = mid;
        }
        return Math.floor((a + b) / 2);
      }
      t0 = t1; a0 = a1;
    }
    return -1;
  }

  /** The name of the light by the sun's height (the app's Light.java). */
  function light(sunAlt) {
    if (sunAlt > 6) return 'Daylight';
    if (sunAlt > -4) return 'Golden hour';
    if (sunAlt > -6) return 'Blue hour';
    if (sunAlt > -18) return 'Twilight';
    return 'Night';
  }

  root.Astro = { bearing, distance, destination, compass, angDiff, norm360, sun, moon, moonLit, moonWaxing, pos, search, nearest, passes, light };
})(window);
