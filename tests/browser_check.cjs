// Smoke test the public sign-in pages. No credentials or writes.
const {chromium} = require('playwright');
const assert = require('node:assert/strict');
const pages = [
  ['POS', 'https://pos.dailyfreevpn.com/login', /daily free pos/i],
  ['SHINGRA', 'https://sr.dailyfreevpn.com/', /shingra/i],
  ['DailyFreeVPN', 'https://dailyfreevpn.com/', /dailyfreevpn/i],
];
(async()=>{
  const browser=await chromium.launch({headless:true});
  try {
    for(const [name, url, title] of pages){
      const origin=new URL(url).origin;
      const page=await browser.newPage();
      const errors=[];
      page.on('pageerror',error=>errors.push(error.name));
      await page.route('**/*',route=>{
        const req=route.request();
        return req.method()==='GET' && new URL(req.url()).origin===origin ? route.continue() : route.abort();
      });
      const response=await page.goto(url,{waitUntil:'domcontentloaded',timeout:40000});
      assert.equal(response.status(),200,name);
      await page.waitForSelector('link[rel="manifest"]',{state:'attached',timeout:15000});
      const manifest=await page.evaluate(async()=> {
        const link=document.querySelector('link[rel="manifest"]');
        if(new URL(link.href).origin!==location.origin)throw Error('Unexpected manifest host');
        const res=await fetch(link.href);
        return res.json();
      });
      assert.match(manifest.name,title);
      assert.equal(manifest.display,'standalone');
      for(const width of [1366,1024,800]){
        await page.setViewportSize({width,height:768});
        await page.waitForTimeout(900);
        const ok=await page.evaluate(()=>document.body.innerText.trim().length>20&&
          document.documentElement.scrollWidth<=innerWidth+1);
        assert.ok(ok,name+' @ '+width);
      }
      assert.deepEqual(errors,[]);
      await page.close();
      console.log(name,'manifest and three desktop sizes passed on',process.platform,process.arch);
    }
  } finally {await browser.close();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
