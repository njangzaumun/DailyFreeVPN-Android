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
    await receipts(browser);
  } finally {await browser.close();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});

async function receipts(browser){
  const root='https://pos.dailyfreevpn.com';
  const page=await browser.newPage({viewport:{width:1024,height:768}});
  await page.route("**/*",route=>{
    const req=route.request();
    return req.method()==='GET' && new URL(req.url()).origin===root ? route.continue() : route.abort();
  });
  try {
    for (const width of [58,80,112]){
      const response=await page.goto(root+'/system-print?mode=test&width='+width,{waitUntil:'domcontentloaded'});
      assert.equal(response.status(),200);
      await page.locator('.ticket').waitFor({timeout:18000});
      await page.emulateMedia({media:'print'});
      await page.evaluate(()=>document.fonts.ready);
      const dims=await page.locator('.ticket').evaluate(t=>({width:t.getBoundingClientRect().width,overflow:t.scrollWidth-t.clientWidth,test:t.innerText.includes('စမ်းသပ်ရန်')}));
      assert.ok(dims.test && dims.overflow<=1 && Math.abs(dims.width-width*96/25.4)<1,JSON.stringify(dims));
      assert.equal(await page.locator('.no-print').isVisible(),false);
      const pdf=await page.pdf({width:width+'mm',height:'150mm',printBackground:true});
      assert.ok(pdf.subarray(0,5).toString()==='%PDF-' && pdf.length>4000);
      console.log('POS print preview and PDF passed',width,'mm',pdf.length,'bytes');
    }
  } finally {await page.close();}
}
