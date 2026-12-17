const http=require('http'),fs=require('fs'),crypto=require('crypto'),{WebSocketServer}=require('ws');
const web=http.createServer((q,r)=>{r.setHeader('content-type','text/html; charset=utf-8');r.end(fs.readFileSync(__dirname+'/index.html'))});
const sessions=new Map(),fails=new Map();
const send=(w,o)=>w&&w.readyState===1&&w.send(JSON.stringify(o));
setInterval(()=>fails.clear(),600000);
new WebSocketServer({server:web,maxPayload:2e6}).on('connection',(ws,req)=>{
  const ip=String(req.headers['x-forwarded-for']||req.socket.remoteAddress).split(',').pop().trim();
  let s,role;
  const end=()=>{if(!s)return;clearTimeout(s.timer);sessions.delete(s.code);const x=s;s=null;x.host.close();x.viewer?.close()};
  ws.on('message',(data,bin)=>{
    if(bin){if(role==='host'&&s?.ok&&s.viewer?.bufferedAmount<1e6)s.viewer.send(data);return}
    let m;try{m=JSON.parse(data)}catch{return}
    if(!m)return;
    if(m.t==='host'&&!role){
      let code;do code=String(crypto.randomInt(1e8)).padStart(8,'0');while(sessions.has(code));
      role='host';s={code,host:ws};sessions.set(code,s);s.timer=setTimeout(()=>ws.close(),300000);send(ws,{t:'code',code});
    }else if(m.t==='join'&&!role){
      const f=fails.get(ip)||0,x=sessions.get(String(m.code));
      if(f>=5||!x||x.viewer){fails.set(ip,f+1);send(ws,{t:'error'});return ws.close()}
      role='viewer';s=x;s.viewer=ws;send(s.host,{t:'request',name:String(m.name||'Sem nome').slice(0,40)});
    }else if(m.t==='allow'&&role==='host'&&s?.viewer){s.ok=true;clearTimeout(s.timer);send(s.viewer,{t:'allowed'})}
  });
  ws.on('close',end);
});
web.listen(process.env.PORT||8080);
