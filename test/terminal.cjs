// Run with Playwright and a local Chromium installation.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const path=require('node:path');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROMIUM||'/usr/bin/chromium',headless:true});
 try{
 const page=await browser.newPage({viewport:{width:360,height:470},isMobile:true,hasTouch:true});
 const errors=[];
 page.on('pageerror',err=>errors.push(String(err)));
 page.on('console',msg=>{if(msg.type()==='error')errors.push(msg.text())});
 await page.route('**/*',route=>{
  const url=new URL(route.request().url());
  const name=url.pathname.split('/').pop();
  if(url.hostname!=='appassets.androidplatform.net'||!name)return route.abort();
  return route.fulfill({path:path.resolve('.build/assets/terminal',name)});
 });
 await page.addInitScript(()=>{
   window.keys=[];window.sizes=[];
   window.AndroidTerminal={size:(x,y)=>sizes.push([x,y]),input:(id,s)=>keys.push([id,s])};
 });
 await page.goto('https://appassets.androidplatform.net/terminal/index.html');
 await page.waitForFunction(()=>sizes.length>0,null,{timeout:5000});
 await page.evaluate(()=>window.startSession(7));
 await page.getByText('/model',{exact:true}).tap();
 await page.getByText('Enter',{exact:true}).tap();
 await page.getByLabel('Down',{exact:true}).tap();
 await page.getByText('Ctrl C',{exact:true}).tap();
 assert.deepEqual(await page.evaluate(()=>keys),[[7,'/model'],[7,'\r'],[7,'\x1b[B'],[7,'\x03']]);
 const before=await page.evaluate(()=>sizes.at(-1));
 await page.setViewportSize({width:680,height:218});
 await page.waitForFunction(width=>sizes.at(-1)[0]>width,before[0],{timeout:3000});
 const after=await page.evaluate(()=>sizes.at(-1));
 assert.ok(after[1]<before[1]);
 await page.evaluate(()=>window.receive(7,btoa('\x1b[32mTest PTY\x1b[0m\r\n')));
 await page.waitForFunction(()=>term.buffer.active.getLine(0).translateToString(true)==='Test PTY',null,{timeout:3000});
 await page.evaluate(()=>window.endSession(7));
 await page.getByText('Enter',{exact:true}).tap();
 assert.equal(await page.evaluate(()=>keys.length),4);
 assert.deepEqual(errors,[]);
 console.log('PASS: terminal keys, ANSI, closed session and resize',before,after);
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
