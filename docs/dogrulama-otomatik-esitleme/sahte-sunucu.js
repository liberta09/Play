// Sahte Supabase: auth/token, PostgREST play_cloud_state (tetikleyicili updated_at, koşullu PATCH), + iki addon manifesti.
const http=require('http'),fs=require('fs');const port=+process.argv[2]||8787,log=process.argv[3];
let row=null,seq=0,hold=0;const U='11111111-1111-4111-8111-111111111111';
const stamp=()=>{const d=new Date().toISOString();return d.slice(0,23)+String(++seq%1000).padStart(3,'0')+'+00:00'};
const L=m=>fs.appendFileSync(log,new Date().toISOString().slice(11,23)+' '+m+'\n');
const sum=p=>`cihaz=${p.deviceName} kaynak=[${(p.sources||[]).map(s=>s.sourceUrl.split('/').slice(-2,-1)+(s.enabled?'':'(kapalı)')+(s.disabledCatalogs?.length?'{'+s.disabledCatalogs+'}':''))}] silme=[${(p.deletedSources||[]).map(s=>s.sourceUrl.split('/').slice(-2,-1))}] gecmis=[${Object.values(p.backups||{}).flatMap(b=>JSON.parse(b).history.map(h=>h.tmdbId+':'+Math.round(h.positionMs/1000)+'s'))}]`;
http.createServer((q,r)=>{let b='';q.on('data',c=>b+=c).on('end',async()=>{
 const u=new URL(q.url,'http://x');const J=(c,o)=>{r.writeHead(c,{'content-type':'application/json'});r.end(JSON.stringify(o))};
 if(u.pathname=='/v.mp4'){const st=fs.statSync(__dirname+'/v.mp4').size,g=(q.headers.range||'').match(/bytes=(\d+)-(\d*)/);const a=g?+g[1]:0,z=g&&g[2]?+g[2]:st-1;r.writeHead(g?206:200,{'content-type':'video/mp4','accept-ranges':'bytes','content-length':z-a+1,...(g?{'content-range':`bytes ${a}-${z}/${st}`}:{})});if(q.method=='HEAD')return r.end();return fs.createReadStream(__dirname+'/v.mp4',{start:a,end:z}).on('error',()=>r.destroy()).pipe(r)}
 if(u.pathname=='/addon/video/manifest.json')return J(200,{id:'test.video',version:'1.0.0',name:'Test VIDEO',description:'t',resources:['stream'],types:['movie'],idPrefixes:['tt'],catalogs:[]});
 if(u.pathname.startsWith('/addon/video/stream/'))return J(200,{streams:[{name:'Test 720p',title:'Test 720p',url:'http://127.0.0.1:'+port+'/v.mp4'}]});
 const m=u.pathname.match(/^\/addon\/([a-z0-9]+)\/manifest\.json$/);
 if(m)return J(200,{id:'test.'+m[1],version:'1.0.0',name:'Test '+m[1].toUpperCase(),description:'t',resources:['catalog'],types:['movie'],catalogs:[{type:'movie',id:'top',name:'Top'},{type:'movie',id:'new',name:'New'}]});
 if(u.pathname.startsWith('/addon/'))return J(200,{metas:[]});
 if(u.pathname=='/state'){if(q.method=='PUT'){row={payload:JSON.parse(b),updated_at:stamp()};L('TEST-YAZ '+sum(row.payload))}return J(200,row)}
 if(u.pathname=='/reset'){row=null;return J(200,{})}
 if(u.pathname=='/hold'){hold=+u.searchParams.get('ms');return J(200,{hold})}
 if(u.pathname=='/auth/v1/token')return J(200,{access_token:'t',refresh_token:'r',expires_in:360000,user:{id:U,email:'test@example.com'}});
 if(u.pathname=='/auth/v1/logout')return J(204,{});
 if(u.pathname=='/rest/v1/play_cloud_state'){
  if(q.method=='GET'){L('OKU');const out=row?[JSON.parse(JSON.stringify(row))]:[];if(hold)await new Promise(s=>setTimeout(s,hold));return J(200,out)}
  const p=JSON.parse(b);
  if(q.method=='POST'){const ignore=(q.headers.prefer||'').includes('ignore-duplicates');if(row&&ignore){L('EKLE çakışma');return J(200,[])}row={payload:p.payload,updated_at:stamp()};L((ignore?'EKLE ':'ESKİ-SÜRÜM-YAZ ')+sum(p.payload));return J(201,[row])}
  if(q.method=='PATCH'){const e=u.searchParams.get('updated_at').slice(3);if(!row||e!=row.updated_at){L('GÜNCELLE çakışma '+p.payload.deviceName);return J(200,[])}row={payload:p.payload,updated_at:stamp()};L('GÜNCELLE '+sum(p.payload));return J(200,[row])}
 }
 J(404,{});
})}).listen(port,'127.0.0.1');
