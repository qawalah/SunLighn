package dev.qawalah.sunwhere.server;

import io.javalin.Javalin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The owner's numbers and two actions (people design, task 6): ban an account, and the older hide a guide. */
final class Admin {
    private final App app;
    private final Store store;
    private final Config cfg;

    private static final Object CLOCK = new Object();
    private static LocalDate day = LocalDate.now(java.time.ZoneOffset.UTC);
    private static long requests;

    Admin(App app, Config cfg) {
        this.app = app;
        this.store = app.store;
        this.cfg = cfg;
    }

    /** Counts every request for today's number; the count starts again at midnight UTC and at a restart. */
    static void countRequest() {
        synchronized (CLOCK) {
            LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
            if (!today.equals(day)) {
                day = today;
                requests = 0;
            }
            requests++;
        }
    }

    private static final long STARTED = System.currentTimeMillis() / 1000;

    /** True when the data folder is on another disk than the root: on Fly that is the volume, so data outlives a restart. */
    private boolean onOwnVolume() {
        try {
            return !Files.getFileStore(cfg.dataDir).equals(Files.getFileStore(Path.of("/")));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static long requestsToday() {
        synchronized (CLOCK) {
            return LocalDate.now(java.time.ZoneOffset.UTC).equals(day) ? requests : 0;
        }
    }

    void routes(Javalin web) {
        web.get("/admin", ctx -> {
            // Names in the stats are user text (a city is whatever a publisher typed): the page builds cells with textContent
            // and, as a second lock, its CSP lets only its own script run (a nonce per response), no inline handlers.
            byte[] n = new byte[16];
            new java.security.SecureRandom().nextBytes(n);
            String nonce = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(n);
            ctx.contentType("text/html; charset=utf-8").header("Cache-Control", "no-store")
                    .header("Content-Security-Policy", "default-src 'none'; script-src 'nonce-" + nonce + "'; style-src 'unsafe-inline'; "
                            + "connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'")
                    .header("X-Content-Type-Options", "nosniff").result(PAGE.replace("%NONCE%", nonce));
        });
        web.get("/api/admin/stats", ctx -> {
            app.requireAdmin(ctx);
            ctx.json(stats());
        });
        web.post("/api/admin/accounts/{handle}/ban", ctx -> ban(ctx, true));
        web.post("/api/admin/accounts/{handle}/unban", ctx -> ban(ctx, false));
    }

    private void ban(io.javalin.http.Context ctx, boolean on) {
        app.requireAdmin(ctx);
        if (!store.setBanned(ctx.pathParam("handle"), on)) throw ApiError.notFound();
        ctx.status(204);
    }

    Map<String, Object> stats() {
        long week = Store.now() - 7L * 86400L;
        Map<String, Object> m = new LinkedHashMap<>();
        Map<String, Object> sv = new LinkedHashMap<>();
        sv.put("data_dir", cfg.dataDir.toString());
        sv.put("volume", onOwnVolume());
        sv.put("started", STARTED);
        sv.put("public_url", String.valueOf(cfg.publicUrl));
        sv.put("admin_token", cfg.adminToken != null && !cfg.adminToken.isEmpty());
        m.put("server", sv);
        Map<String, Object> acc = new LinkedHashMap<>();
        acc.put("total", store.count("SELECT COUNT(*) FROM account"));
        acc.put("new_7d", store.count("SELECT COUNT(*) FROM account WHERE created>=?", week));
        acc.put("banned", store.count("SELECT COUNT(*) FROM account WHERE banned=1"));
        m.put("accounts", acc);
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("total", store.count("SELECT COUNT(*) FROM guide"));
        g.put("public", store.count("SELECT COUNT(*) FROM guide WHERE level='public'"));
        g.put("friends", store.count("SELECT COUNT(*) FROM guide WHERE level='friends'"));
        g.put("link", store.count("SELECT COUNT(*) FROM guide WHERE level='link'"));
        g.put("hidden", store.count("SELECT COUNT(*) FROM guide WHERE hidden=1"));
        m.put("guides", g);
        long[] media = media();
        m.put("photos", media[0]);
        m.put("storage_bytes", media[1]);
        m.put("db_bytes", dbBytes());
        m.put("likes", store.count("SELECT COUNT(*) FROM like_"));
        m.put("follows", store.count("SELECT COUNT(*) FROM follow"));
        m.put("friendships", store.count("SELECT COUNT(*) FROM friend WHERE state='accepted'"));
        m.put("pending_requests", store.count("SELECT COUNT(*) FROM friend WHERE state='pending'"));
        m.put("blocks", store.count("SELECT COUNT(*) FROM block"));
        m.put("ratings", store.count("SELECT COUNT(*) FROM rating"));
        m.put("open_reports", store.count("SELECT COUNT(*) FROM report r JOIN guide g ON g.id=r.guide_id WHERE g.hidden=0"));
        List<Map<String, Object>> cities = new ArrayList<>();
        for (String[] c : store.topCities(10)) cities.add(Map.of("name", c[0], "guides", Integer.parseInt(c[1])));
        m.put("top_cities", cities);
        m.put("requests_today", requestsToday());
        return m;
    }

    /** {photo files, bytes of everything under media}. */
    private long[] media() {
        long[] out = new long[2];
        Path root = cfg.dataDir.resolve("media");
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                out[1] += Files.size(p);
                if (p.getFileName().toString().startsWith("photo-")) out[0]++;
            }
        } catch (IOException e) {
            // a number that cannot be read is left as it was counted so far
        }
        return out;
    }

    private long dbBytes() {
        long n = 0;
        for (String suffix : new String[]{"", "-wal", "-shm"}) {
            try {
                Path p = store.file.resolveSibling(store.file.getFileName() + suffix);
                if (Files.isRegularFile(p)) n += Files.size(p);
            } catch (IOException e) {
                // as above
            }
        }
        return n;
    }

    private static final String PAGE = """
            <!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>SunWhere admin</title><meta name="robots" content="noindex"><meta name="color-scheme" content="light dark">
            <style>
            :root{--bg:#ECEBE7;--card:#F8F7F4;--ink:#1D1D1B;--mute:#6B6A66;--line:#D9D7D1;--acc:#EE5A1E;--ok:#2E8B57;--bad:#C0392B}
            @media(prefers-color-scheme:dark){:root{--bg:#101318;--card:#181C23;--ink:#ECEBE7;--mute:#9A9893;--line:#2A2F38;--ok:#4CC38A;--bad:#FF6B5B}}
            *{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:15px/1.45 system-ui,sans-serif}
            main{max-width:760px;margin:0 auto;padding:20px 16px 48px}
            header{display:flex;align-items:center;gap:10px;margin-bottom:16px}
            header i{width:28px;height:28px;border-radius:0 0 0 28px;background:var(--acc);display:block}
            h1{font-size:22px;margin:0;flex:1}h2{font-size:12px;letter-spacing:.06em;text-transform:uppercase;color:var(--mute);margin:26px 0 8px}
            .card{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:14px}
            .row{display:flex;gap:8px}.row input{flex:1;min-width:0}
            input,button{font:inherit;padding:11px 12px;border-radius:10px;border:1px solid var(--line);background:var(--bg);color:var(--ink)}
            button{background:var(--acc);color:#fff;border:0;font-weight:600;cursor:pointer}button.alt{background:transparent;color:var(--ink);border:1px solid var(--line)}
            .grid{display:grid;grid-template-columns:repeat(2,1fr);gap:10px}
            @media(min-width:560px){.grid{grid-template-columns:repeat(4,1fr)}}
            .stat{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:12px 14px}
            .stat b{display:block;font-size:26px;line-height:1.1;font-variant-numeric:tabular-nums}.stat span{color:var(--mute);font-size:13px}
            .stat.warn b{color:var(--bad)}
            .pill{display:inline-block;padding:3px 10px;border-radius:99px;font-size:13px;font-weight:600;border:1px solid var(--line)}
            .ok{color:var(--ok)}.bad{color:var(--bad)}
            ol{margin:0;padding-left:22px}li{padding:4px 0}li span{color:var(--mute)}
            .act{display:grid;gap:10px}#msg{min-height:20px;color:var(--bad);margin:10px 0 0}#msg.good{color:var(--ok)}
            </style></head>
            <body><main>
            <header><i></i><h1>SunWhere admin</h1><button class="alt" id="out_" hidden>Sign out</button></header>
            <div class="card" id="login"><div class="row"><input id="tok" type="password" placeholder="Admin token" autocomplete="off"><button id="go">Show</button></div></div>
            <p id="msg"></p>
            <div id="dash" hidden>
              <h2>Server</h2><div class="card" id="server"></div>
              <h2>People</h2><div class="grid" id="people"></div>
              <h2>Guides</h2><div class="grid" id="guides"></div>
              <h2>Activity</h2><div class="grid" id="activity"></div>
              <h2>Storage</h2><div class="grid" id="storage"></div>
              <h2>Top cities</h2><div class="card"><ol id="cities"></ol></div>
              <h2>Actions</h2>
              <div class="card act">
                <div class="row"><input id="who" placeholder="@handle"><button data-do="ban">Ban</button><button class="alt" data-do="unban">Unban</button></div>
                <div class="row"><input id="gid" placeholder="Guide id"><button data-do="hide">Hide</button><button class="alt" data-do="unhide">Unhide</button></div>
              </div>
            </div>
            <script nonce="%NONCE%">
            const $=id=>document.getElementById(id);
            const tok=()=>sessionStorage.getItem('t')||'';
            const mb=v=>(v/1048576).toFixed(2)+' MB';
            function stat(box,label,val,warn){const d=document.createElement('div'),b=document.createElement('b'),s=document.createElement('span');
              d.className='stat'+(warn?' warn':'');b.textContent=val;s.textContent=label;d.append(b,s);box.append(d)}
            function fill(id,items){const box=$(id);box.replaceChildren();for(const [l,v,w] of items)stat(box,l,v,w)}
            function server(sv){const box=$('server');box.replaceChildren();
              const line=(t,ok)=>{const p=document.createElement('p');p.style.margin='4px 0';const a=document.createElement('span');
                a.className='pill '+(ok?'ok':'bad');a.textContent=ok?'OK':'Check';p.append(a,' ',t);box.append(p)};
              line('Data folder '+sv.data_dir+(sv.volume?' is on its own volume (kept between restarts)':' is NOT on a separate volume: data is lost on restart'),sv.volume);
              line('Up since '+new Date(sv.started*1000).toLocaleString(),true);
              line('Public address '+sv.public_url,!/localhost/.test(sv.public_url));
              line(sv.admin_token?'Admin token is set':'Admin token is not set',sv.admin_token)}
            async function load(){
              const r=await fetch('/api/admin/stats',{headers:{'X-Admin-Token':tok()}});
              if(!r.ok){$('msg').textContent='Not allowed.';$('dash').hidden=true;$('login').hidden=false;return}
              const j=await r.json();$('msg').textContent='';$('login').hidden=true;$('dash').hidden=false;$('out_').hidden=false;
              server(j.server);
              fill('people',[['accounts',j.accounts.total],['new this week',j.accounts.new_7d],['banned',j.accounts.banned,j.accounts.banned>0],['pending requests',j.pending_requests]]);
              fill('guides',[['guides',j.guides.total],['public',j.guides.public],['friends',j.guides.friends],['link only',j.guides.link],
                ['hidden',j.guides.hidden,j.guides.hidden>0],['open reports',j.open_reports,j.open_reports>0]]);
              fill('activity',[['requests today',j.requests_today],['likes',j.likes],['follows',j.follows],['friendships',j.friendships],['blocks',j.blocks],['ratings',j.ratings]]);
              fill('storage',[['photos',j.photos],['photo files',mb(j.storage_bytes)],['database',mb(j.db_bytes)]]);
              const ol=$('cities');ol.replaceChildren();
              if(!j.top_cities.length){const li=document.createElement('li');li.textContent='None yet';ol.append(li)}
              for(const c of j.top_cities){const li=document.createElement('li'),n=document.createElement('span');li.textContent=c.name+' ';n.textContent=c.guides+' guides';li.append(n);ol.append(li)}}
            $('go').onclick=()=>{sessionStorage.setItem('t',$('tok').value);load()};
            $('tok').onkeydown=e=>{if(e.key==='Enter')$('go').onclick()};
            $('out_').onclick=()=>{sessionStorage.removeItem('t');location.reload()};
            document.querySelectorAll('[data-do]').forEach(b=>b.onclick=async()=>{
              const d=b.dataset.do,path=d==='ban'||d==='unban'?'/api/admin/accounts/'+encodeURIComponent($('who').value.replace('@',''))+'/'+d
                :'/api/admin/guides/'+encodeURIComponent($('gid').value)+'/'+d;
              const r=await fetch(path,{method:'POST',headers:{'X-Admin-Token':tok()}});
              $('msg').className=r.ok?'good':'';$('msg').textContent=r.ok?'Done.':'Failed ('+r.status+').';if(r.ok)load()});
            if(tok())load();
            </script></main></body></html>
            """;
}
