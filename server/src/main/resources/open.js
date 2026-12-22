(function(){
// A shared shot, /s/#CODE. The part after the # never reaches a server: it is read here, on this device.
var $=function(i){return document.getElementById(i)},put=function(i,t){$(i).textContent=t},code=location.hash.replace(/^#(d=)?/,"");
if(!/^[A-Za-z0-9_-]{8,3000}$/.test(code)){$("none").hidden=false;$("keys").hidden=true;$("sub").hidden=true;return}
var ua=navigator.userAgent,go=$("open");
if(go){
// back here with ?web when the app is not there, so it is tried once and never again and again
var back=location.origin+"/s/?web=1#"+code,intent="intent://shot?d="+code+"#Intent;scheme=sunwhere;package=dev.qawalah.sunlighn;S.browser_fallback_url="+encodeURIComponent(back)+";end";
go.href=intent;
if(!/[?&]web=/.test(location.search)&&!/; wv\)|FBA[NV]|Instagram/.test(ua))setTimeout(function(){location.href=intent},400)}
if(!window.DecompressionStream)return;
var raw=Uint8Array.from(atob(code.replace(/-/g,"+").replace(/_/g,"/")),function(c){return c.charCodeAt(0)});
new Response(new Blob([raw]).stream().pipeThrough(new DecompressionStream("deflate-raw"))).text().then(function(t){
var f=t.split("|"),r=Math.PI/180,txt=function(s){return decodeURIComponent(s.replace(/\+/g," ")).replace(/[\u0000-\u001f\u202a-\u202e\u2066-\u2069]+/g," ").trim().slice(0,100)};
if(f.length<14||f[0]!=="1")return;
var a=+f[2],o=+f[3],b=+f[4],p=+f[5],ms=+f[9],moon=f[10]==="1",body=moon?"moon":"sun";
if(!(Math.abs(a)<=90&&Math.abs(b)<=90&&Math.abs(o)<=180&&Math.abs(p)<=180))return;
var name=txt(f[1]),subj=txt(f[11]),title=/^(shot( \d+)?)?$/i.test(name)?subj||"A shot":name,of=subj||"the subject";
var dl=(p-o)*r,y=Math.sin(dl)*Math.cos(b*r),x=Math.cos(a*r)*Math.sin(b*r)-Math.sin(a*r)*Math.cos(b*r)*Math.cos(dl),az=(Math.atan2(y,x)/r+360)%360;
var h=Math.pow(Math.sin((b-a)*r/2),2)+Math.cos(a*r)*Math.cos(b*r)*Math.pow(Math.sin(dl/2),2),d=12742000*Math.asin(Math.sqrt(h));
var w=function(z){return["N","NNE","NE","ENE","E","ESE","SE","SSE","S","SSW","SW","WSW","W","WNW","NW","NNW"][Math.round(((z%360)+360)%360/22.5)%16]};
var far=d<995?(d<500?Math.round(d):Math.round(d/10)*10)+" m":(d/1000).toFixed(d<10000?1:0)+" km";
var stand="Stand "+far+" "+w(az+180)+" of "+of+", looking "+w(az)+"."+(f[6]==="1"?" The "+body+" is behind you.":"");
put("title",title);document.title=title+" \u00b7 SunWhere";put("sub","A shot from SunWhere");put("stand",stand);
$("kind").className="kind "+(moon?"m":"s");put("kind","The "+body+(f[6]==="1"?" behind you":" behind "+of));
if(moon)document.body.className="mo";
var at=a.toFixed(6)+","+o.toFixed(6);
$("go").href="https://www.google.com/maps/dir/?api=1&destination="+at;
$("look").href="https://www.google.com/maps/@?api=1&map_action=pano&viewpoint="+at+"&heading="+Math.round(az);
$("map").href="https://www.openstreetmap.org/?mlat="+a.toFixed(6)+"&mlon="+o.toFixed(6)+"#map=17/"+a.toFixed(5)+"/"+o.toFixed(5);
if(ms>0){
var when=new Date(ms),q=function(s){return s.replace(/([\\;,])/g,"\\$1")},u=function(t){return new Date(t).toISOString().replace(/[-:]|\.\d+/g,"")};
put("time",when.toLocaleTimeString("en-US",{hour:"numeric",minute:"2-digit"}));
put("day",when.toLocaleDateString("en-US",{weekday:"long",month:"short",day:"numeric",year:"numeric"}));
put("zone","The time is in your own time zone, not the place's."+(ms<Date.now()?" This moment has passed.":""));
if(ms<Date.now())$("ics").hidden=true;
else{$("ics").download="shot.ics";$("ics").href=URL.createObjectURL(new Blob([["BEGIN:VCALENDAR","VERSION:2.0","PRODID:-//SunWhere//Guides//EN","BEGIN:VEVENT","UID:"+ms+"-"+code.slice(0,16)+"@sunwhere","DTSTAMP:"+u(Date.now()),"DTSTART:"+u(ms),"DTEND:"+u(ms+18e5),"SUMMARY:"+q(title),"LOCATION:"+q(stand+" ("+at+")"),"GEO:"+at.replace(",",";"),"BEGIN:VALARM","ACTION:DISPLAY","TRIGGER:-PT30M","DESCRIPTION:"+q(title),"END:VALARM","END:VEVENT","END:VCALENDAR",""].join("\r\n")],{type:"text/calendar"}))}
}else{put("day","Any day the "+body+" lines up");$("time").hidden=true;$("ics").hidden=true}
$("shot").hidden=false}).catch(function(){})})();
