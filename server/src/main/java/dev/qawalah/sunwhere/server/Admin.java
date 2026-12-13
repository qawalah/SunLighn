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

/** The owner's numbers, what is behind each (a list per tile), and the actions: ban, set a password, hide a guide. */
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
        web.post("/api/admin/accounts/{handle}/password", this::password);
        web.get("/api/admin/list/{what}", ctx -> {
            app.requireAdmin(ctx);
            ctx.json(list(ctx.pathParam("what"), ctx.queryParam("city")));
        });
    }

    /** Sets a new password for an account: the one typed, or a new one made here (said once). Its phones are signed out. */
    private void password(io.javalin.http.Context ctx) {
        app.requireAdmin(ctx);
        String typed = "";
        String body = ctx.body();
        if (body != null && !body.isBlank()) {
            try {
                typed = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).path("password").asText("");
            } catch (IOException e) {
                throw ApiError.bad("The body is not JSON.");
            }
        }
        String pw = typed.isEmpty() ? Text.recoveryCode() : typed;
        if (pw.length() < 8 || pw.length() > 100) throw ApiError.bad("A password is 8 to 100 characters.");
        if (!store.adminSetPassword(ctx.pathParam("handle").replace("@", ""), pw)) throw ApiError.notFound();
        ctx.json(Map.of("password", pw, "made", typed.isEmpty()));
    }

    private static final String ACCOUNT_ROWS = "SELECT a.handle, a.name, COALESCE(a.email,'') AS email, a.created, a.banned,"
            + " (SELECT COUNT(*) FROM guide g WHERE g.owner=a.id) AS guides FROM account a ";
    private static final String GUIDE_ROWS = "SELECT g.id, g.title, g.city, a.handle AS owner, g.level, g.hidden,"
            + " (SELECT COUNT(*) FROM report r WHERE r.guide_id=g.id) AS reports, g.updated FROM guide g JOIN account a ON a.id=g.owner ";

    /** What is behind a tile: {kind: account | guide | other, rows}. At most 500 rows, newest first. */
    Map<String, Object> list(String what, String city) {
        String kind = "other";
        List<Map<String, Object>> rows;
        switch (what) {
            case "accounts" -> { kind = "account"; rows = store.rows(ACCOUNT_ROWS + "ORDER BY a.created DESC LIMIT 500"); }
            case "new_7d" -> { kind = "account"; rows = store.rows(ACCOUNT_ROWS + "WHERE a.created>=? ORDER BY a.created DESC LIMIT 500", Store.now() - 7L * 86400L); }
            case "banned" -> { kind = "account"; rows = store.rows(ACCOUNT_ROWS + "WHERE a.banned=1 ORDER BY a.created DESC LIMIT 500"); }
            case "guides" -> { kind = "guide"; rows = store.rows(GUIDE_ROWS + "ORDER BY g.updated DESC LIMIT 500"); }
            case "public", "friends", "link" -> { kind = "guide"; rows = store.rows(GUIDE_ROWS + "WHERE g.level=? ORDER BY g.updated DESC LIMIT 500", what); }
            case "hidden" -> { kind = "guide"; rows = store.rows(GUIDE_ROWS + "WHERE g.hidden=1 ORDER BY g.updated DESC LIMIT 500"); }
            case "city" -> { kind = "guide"; rows = store.rows(GUIDE_ROWS + "WHERE g.city_slug=? AND g.level='public' AND g.hidden=0 ORDER BY g.updated DESC LIMIT 500",
                    city == null ? "" : city); }
            case "reports" -> { kind = "guide"; rows = store.rows("SELECT g.id, g.title, o.handle AS owner, a.handle AS reported_by, r.reason, r.created"
                    + " FROM report r JOIN guide g ON g.id=r.guide_id JOIN account a ON a.id=r.account_id JOIN account o ON o.id=g.owner"
                    + " WHERE g.hidden=0 ORDER BY r.created DESC LIMIT 500"); }
            case "pending" -> rows = store.rows("SELECT x.handle AS asked_by, y.handle AS asked, f.created FROM friend f"
                    + " JOIN account x ON x.id=f.a JOIN account y ON y.id=f.b WHERE f.state='pending' ORDER BY f.created DESC LIMIT 500");
            case "friendships" -> rows = store.rows("SELECT x.handle AS friend, y.handle AS and_friend, f.created FROM friend f"
                    + " JOIN account x ON x.id=f.a JOIN account y ON y.id=f.b WHERE f.state='accepted' ORDER BY f.created DESC LIMIT 500");
            case "follows" -> rows = store.rows("SELECT x.handle AS follower, y.handle AS follows, f.created FROM follow f"
                    + " JOIN account x ON x.id=f.follower JOIN account y ON y.id=f.followee ORDER BY f.created DESC LIMIT 500");
            case "blocks" -> rows = store.rows("SELECT x.handle AS blocker, y.handle AS blocked, b.created FROM block b"
                    + " JOIN account x ON x.id=b.blocker JOIN account y ON y.id=b.blocked ORDER BY b.created DESC LIMIT 500");
            case "likes" -> { kind = "guide"; rows = store.rows("SELECT g.id, g.title, a.handle AS liked_by,"
                    + " CASE WHEN l.photo=0 THEN 'guide' ELSE 'photo ' || l.photo END AS what, l.created FROM like_ l"
                    + " JOIN guide g ON g.id=l.guide JOIN account a ON a.id=l.account ORDER BY l.created DESC LIMIT 500"); }
            case "ratings" -> { kind = "guide"; rows = store.rows("SELECT g.id, g.title, a.handle AS rated_by, r.stars FROM rating r"
                    + " JOIN guide g ON g.id=r.guide_id JOIN account a ON a.id=r.account_id ORDER BY g.id LIMIT 500"); }
            case "photos" -> { kind = "guide"; rows = photoRows(); }
            default -> throw ApiError.notFound();
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", kind);
        m.put("rows", rows);
        return m;
    }

    /** Each guide with photo files: its id, title, owner, how many and their size. */
    private List<Map<String, Object>> photoRows() {
        List<Map<String, Object>> out = new ArrayList<>();
        Path root = cfg.dataDir.resolve("media");
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> dirs = Files.list(root)) {
            for (Path d : (Iterable<Path>) dirs.filter(Files::isDirectory)::iterator) {
                long n = 0, bytes = 0;
                try (Stream<Path> f = Files.list(d)) {
                    for (Path p : (Iterable<Path>) f.filter(x -> x.getFileName().toString().startsWith("photo-"))::iterator) {
                        n++;
                        bytes += Files.size(p);
                    }
                }
                if (n == 0) continue;
                String id = d.getFileName().toString();
                List<Map<String, Object>> g = store.rows("SELECT g.title, a.handle FROM guide g JOIN account a ON a.id=g.owner WHERE g.id=?", id);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", id);
                m.put("title", g.isEmpty() ? "(guide gone)" : g.get(0).get("title"));
                m.put("owner", g.isEmpty() ? "" : g.get(0).get("handle"));
                m.put("photos", n);
                m.put("size", String.format(java.util.Locale.ROOT, "%.2f MB", bytes / 1048576.0));
                out.add(m);
            }
        } catch (IOException e) {
            // what was read so far is shown
        }
        return out;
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
        for (String[] c : store.topCities(10)) cities.add(Map.of("name", c[0], "guides", Integer.parseInt(c[1]), "slug", c[2]));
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
            .row{display:flex;flex-wrap:wrap;gap:8px}.row input{flex:1 1 160px;min-width:0}.row button{flex:0 0 auto}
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
            .stat.go{cursor:pointer;position:relative}.stat.go:hover{border-color:var(--acc)}.stat.go:focus-visible{outline:2px solid var(--acc);outline-offset:2px}
            .stat.go:after{content:'\\203A';position:absolute;right:12px;top:10px;color:var(--mute);font-size:20px}
            li.go{cursor:pointer}li.go:hover{color:var(--acc)}
            .lhead{display:flex;align-items:center;gap:10px;margin:4px 0 12px}.lhead h2{margin:0;flex:1;font-size:18px;letter-spacing:0;text-transform:none;color:var(--ink)}
            .item{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:12px 14px;margin-bottom:10px}
            .item h3{margin:0 0 4px;font-size:16px;overflow-wrap:anywhere}.item p{margin:2px 0;color:var(--mute);font-size:13px;overflow-wrap:anywhere}
            .item p b{color:var(--ink);font-weight:500}.item .keys{display:flex;flex-wrap:wrap;gap:8px;margin-top:10px}
            .item .keys button,.item .keys a{padding:8px 12px;font-size:14px}.item a{color:var(--ink);text-decoration:none;border:1px solid var(--line);border-radius:10px}
            .tag{display:inline-block;margin-left:6px;padding:1px 8px;border-radius:99px;font-size:12px;border:1px solid var(--bad);color:var(--bad);vertical-align:2px}
            .secret{margin-top:10px;padding:10px 12px;border:1px dashed var(--acc);border-radius:10px;display:flex;gap:8px;align-items:center;flex-wrap:wrap}
            .secret code{font-size:16px;font-weight:600;flex:1;user-select:all}
            .empty{color:var(--mute);padding:8px 2px}
            .act{display:grid;gap:10px}#msg{min-height:20px;color:var(--bad);margin:10px 0 0}#msg.good{color:var(--ok)}
            </style></head>
            <body><main>
            <header><i></i><h1>SunWhere admin</h1><button class="alt" id="out_" hidden>Sign out</button></header>
            <div class="card" id="login"><div class="row"><input id="tok" type="password" placeholder="Admin token" autocomplete="off"><button id="go">Show</button></div></div>
            <p id="msg"></p>
            <div id="list" hidden>
              <div class="lhead"><button class="alt" id="back">&#8249; Back</button><h2 id="ltitle"></h2></div>
              <div id="rows"></div>
            </div>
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
                <div class="row"><input id="pw" type="text" autocomplete="off" placeholder="New password, or empty"><button data-do="password">Set password</button></div>
                <div id="secret"></div>
                <div class="row"><input id="gid" placeholder="Guide id"><button data-do="hide">Hide</button><button class="alt" data-do="unhide">Unhide</button></div>
              </div>
            </div>
            <script nonce="%NONCE%">
            const $=id=>document.getElementById(id);
            const tok=()=>sessionStorage.getItem('t')||'';
            const mb=v=>(v/1048576).toFixed(2)+' MB';
            function stat(box,label,val,warn,key){const d=document.createElement('div'),b=document.createElement('b'),s=document.createElement('span');
              d.className='stat'+(warn?' warn':'')+(key?' go':'');b.textContent=val;s.textContent=label;d.append(b,s);
              if(key){d.tabIndex=0;d.setAttribute('role','button');const open=()=>openList(key,label);d.onclick=open;
                d.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();open()}}}
              box.append(d)}
            function fill(id,items){const box=$(id);box.replaceChildren();for(const [l,v,w,k] of items)stat(box,l,v,w,k)}
            const when=t=>new Date(t*1000).toLocaleString();
            const el=(tag,text,cls)=>{const e=document.createElement(tag);if(text!=null)e.textContent=text;if(cls)e.className=cls;return e};
            let shown=null;
            async function openList(what,label,city){
              const r=await fetch('/api/admin/list/'+what+(city?'?city='+encodeURIComponent(city):''),{headers:{'X-Admin-Token':tok()}});
              if(!r.ok){$('msg').className='';$('msg').textContent='Could not load ('+r.status+').';return}
              const j=await r.json();shown=[what,label,city];
              $('ltitle').textContent=label.charAt(0).toUpperCase()+label.slice(1)+' · '+j.rows.length;$('msg').textContent='';
              const box=$('rows');box.replaceChildren();
              if(!j.rows.length)box.append(el('p','Nothing here.','empty'));
              for(const row of j.rows)box.append(item(j.kind,row));
              if($('list').hidden)history.pushState({list:1},'');
              $('dash').hidden=true;$('list').hidden=false;window.scrollTo(0,0)}
            function closeList(){$('list').hidden=true;$('dash').hidden=false;shown=null;load()}
            $('back').onclick=()=>history.back();
            window.onpopstate=()=>{if(!$('list').hidden)closeList()};
            function refresh(){if(shown)openList(...shown)}
            async function post(path,body){return fetch(path,{method:'POST',headers:Object.assign({'X-Admin-Token':tok()},body?{'Content-Type':'application/json'}:{}),
              body:body?JSON.stringify(body):undefined})}
            function secret(box,handle,pw){box.replaceChildren();const d=el('div',null,'secret');d.append(el('span','New password for @'+handle+':'),el('code',pw));
              const c=el('button','Copy','alt');c.onclick=()=>navigator.clipboard.writeText(pw).then(()=>c.textContent='Copied');d.append(c,
              el('span','Shown once. Their phones are signed out; they sign in with it in Settings, Sharing online, I have an account.'));box.append(d)}
            async function resetPw(handle,pw,box){
              const r=await post('/api/admin/accounts/'+encodeURIComponent(handle)+'/password',pw?{password:pw}:null);
              if(!r.ok){let t='Failed ('+r.status+').';try{t=(await r.json()).error||t}catch(e){}$('msg').className='';$('msg').textContent=t;return false}
              secret(box,handle,(await r.json()).password);return true}
            const SKIP=new Set(['id','title','handle','name','banned','hidden']);
            function item(kind,row){const d=el('div',null,'item');
              const head=kind==='account'?'@'+row.handle+(row.name?' · '+row.name:''):kind==='guide'?(row.title||row.id):null;
              if(head){const h=el('h3',head);if(row.banned)h.append(el('span','banned','tag'));if(row.hidden)h.append(el('span','hidden','tag'));d.append(h)}
              for(const [k,v] of Object.entries(row)){if(head&&SKIP.has(k))continue;if(v===''||v==null)continue;
                const p=el('p',k.replace(/_/g,' ')+' ');p.append(el('b',k==='created'||k==='updated'?when(v):String(v)));d.append(p)}
              const keys=el('div',null,'keys'),out=el('div');
              if(kind==='account'){
                const ban=el('button',row.banned?'Unban':'Ban',row.banned?'alt':'');
                ban.onclick=async()=>{const r=await post('/api/admin/accounts/'+encodeURIComponent(row.handle)+'/'+(row.banned?'unban':'ban'));if(r.ok)refresh()};
                const pw=el('button','New password','alt');
                pw.onclick=()=>{if(confirm('Make a new password for @'+row.handle+'? Their old one stops working and their phones are signed out.'))resetPw(row.handle,'',out)};
                keys.append(pw,ban)}
              if(kind==='guide'&&row.id){
                const idp=el('p','id ');idp.append(el('b',row.id));d.append(idp);
                const a=el('a','Open page');a.href='/g/'+encodeURIComponent(row.id);a.target='_blank';a.rel='noopener';keys.append(a);
                if('hidden' in row){const h=el('button',row.hidden?'Unhide':'Hide',row.hidden?'alt':'');
                  h.onclick=async()=>{const r=await post('/api/admin/guides/'+encodeURIComponent(row.id)+'/'+(row.hidden?'unhide':'hide'));if(r.ok)refresh()};keys.append(h)}}
              if(keys.childNodes.length)d.append(keys);d.append(out);return d}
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
              fill('people',[['accounts',j.accounts.total,0,'accounts'],['new this week',j.accounts.new_7d,0,'new_7d'],['banned',j.accounts.banned,j.accounts.banned>0,'banned'],['pending requests',j.pending_requests,0,'pending']]);
              fill('guides',[['guides',j.guides.total,0,'guides'],['public',j.guides.public,0,'public'],['friends',j.guides.friends,0,'friends'],['link only',j.guides.link,0,'link'],
                ['hidden',j.guides.hidden,j.guides.hidden>0,'hidden'],['open reports',j.open_reports,j.open_reports>0,'reports']]);
              fill('activity',[['requests today',j.requests_today],['likes',j.likes,0,'likes'],['follows',j.follows,0,'follows'],['friendships',j.friendships,0,'friendships'],['blocks',j.blocks,0,'blocks'],['ratings',j.ratings,0,'ratings']]);
              fill('storage',[['photos',j.photos,0,'photos'],['photo files',mb(j.storage_bytes),0,'photos'],['database',mb(j.db_bytes)]]);
              const ol=$('cities');ol.replaceChildren();
              if(!j.top_cities.length){const li=document.createElement('li');li.textContent='None yet';ol.append(li)}
              for(const c of j.top_cities){const li=document.createElement('li'),n=document.createElement('span');li.textContent=c.name+' ';n.textContent=c.guides+(c.guides===1?' guide':' guides');li.append(n);
                li.className='go';li.tabIndex=0;li.onclick=()=>openList('city',c.name,c.slug);li.onkeydown=e=>{if(e.key==='Enter')li.onclick()};ol.append(li)}}
            $('go').onclick=()=>{sessionStorage.setItem('t',$('tok').value);load()};
            $('tok').onkeydown=e=>{if(e.key==='Enter')$('go').onclick()};
            $('out_').onclick=()=>{sessionStorage.removeItem('t');location.reload()};
            document.querySelectorAll('[data-do]').forEach(b=>b.onclick=async()=>{
              const d=b.dataset.do;
              if(d==='password'){const h=$('who').value.replace('@','').trim();if(!h){$('msg').className='';$('msg').textContent='Type the @handle first.';return}
                if(await resetPw(h,$('pw').value,$('secret'))){$('pw').value='';$('msg').className='good';$('msg').textContent='Done.'}return}
              const path=d==='ban'||d==='unban'?'/api/admin/accounts/'+encodeURIComponent($('who').value.replace('@',''))+'/'+d
                :'/api/admin/guides/'+encodeURIComponent($('gid').value)+'/'+d;
              const r=await fetch(path,{method:'POST',headers:{'X-Admin-Token':tok()}});
              $('msg').className=r.ok?'good':'';$('msg').textContent=r.ok?'Done.':'Failed ('+r.status+').';if(r.ok)load()});
            if(tok())load();
            </script></main></body></html>
            """;
}
