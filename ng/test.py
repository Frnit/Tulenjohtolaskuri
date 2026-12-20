from pathlib import Path
from zipfile import ZipFile
from playwright.sync_api import sync_playwright
apk=Path('dist/NG-1.3-test1.apk')
with ZipFile(apk) as z:
 assert z.testzip() is None
 assert z.read('classes.dex').startswith(b'dex\n')
 html=z.read('assets/index.html')
 assert html==Path('assets/index.html').read_bytes()
print('PASS APK ZIP, DEX and embedded HTML')
with sync_playwright() as pw:
 b=pw.chromium.launch(executable_path='/usr/bin/chromium')
 p=b.new_page(viewport={'width':390,'height':844},has_touch=True,is_mobile=True)
 p.set_default_timeout(3000)
 errors=[];requests=[]
 p.on('pageerror',lambda e: errors.append(str(e)))
 p.on('request',lambda r:requests.append(r.url))
 url='https://appassets.androidplatform.net/index.html'
 p.route('**/*',lambda r:r.fulfill(body=html,content_type='text/html') if r.request.url==url else r.abort())
 p.goto(url)
 tap=p.tap
 menu='nav [data-page="Valikko"]'
 display='nav [data-page="Näyttö"]'
 def back():assert p.evaluate('ngBack()')
 def snap(name):p.screenshot(path='dist/'+name+'.png')
 assert p.evaluate('!prefs.left && !ngBack()')
 tap(display)
 assert not p.is_visible('#full')
 for f in ('16','18','20'):
  p.select_option('#font',f)
  assert p.eval_on_selector('section label','e=>getComputedStyle(e).fontSize')==f+'px'
 for theme in ['light','contrast','dark']:
  p.select_option('#theme',theme)
  assert theme in p.get_attribute('body','class')
 snap('naytto')
 back()
 tap(menu);tap('section [data-page="Sijoittelu"]')
 tap('#left');back();back()
 p.reload()
 assert p.evaluate("prefs.font==='20' && prefs.left")
 print('PASS themes, font sizes, Back, settings after reload')
 for w,h in [(885,360),(375,690),(568,320),(320,568),(844,390),(390,844),(735,286)]:
  p.set_viewport_size(dict(width=w,height=h));p.wait_for_timeout(170)
  assert not p.is_visible('dialog')
  assert p.evaluate("prefs.font==='20' && prefs.left")
  assert p.evaluate("q('nav').getBoundingClientRect().bottom<=innerHeight+1 && q('nav').scrollWidth<=q('nav').clientWidth")
  if w>h: assert p.locator('nav').bounding_box()['x']<40
  assert p.get_attribute('#home','href')==url.replace('index.html','preview')
  p.touchscreen.tap(w//2,h//2);back()
  tap(menu)
  assert p.evaluate("panel.scrollTop===0 && result==='Valikko alussa'")
  tap('section [data-page="Diagnostiikka"]')
  assert '1301' in p.inner_text('#summary')
  tap('#selectReport')
  assert '1301' in p.evaluate("getSelection().toString()")
  back()
  p.evaluate("panel.scrollTop=500")
  p.wait_for_timeout(100)
  print('PASS',w,h,'scroll',p.evaluate('panel.scrollTop'))
 tap('section [data-page="Asetukset"]')
 tap('#reset');p.reload()
 assert p.evaluate("!prefs.left && prefs.font==='16' && localStorage.getItem(key)===null")
 snap('vaaka')
 p.set_viewport_size(dict(width=390,height=844));p.wait_for_timeout(150);snap('pysty')
 p.evaluate("localStorage.setItem(key,'broken')");p.reload()
 assert p.evaluate("prefs.font==='16' && storage==='Luku epäonnistui'")
 p.evaluate("()=>{Storage.prototype.setItem=()=>{throw Error('blocked')}}")
 tap(display);p.select_option('#font','18')
 assert 'ei ole' in p.inner_text('#saveMsg')
 p.route("https://localhost/**",lambda r:r.fulfill(body=html,content_type="text/html"))
 p.goto("https://localhost/");tap(display)
 assert p.is_visible("#full")
 tap("#full");p.wait_for_function("document.fullscreenElement!==null")
 p.evaluate("document.exitFullscreen()")
 print("PASS browser fullscreen")
 assert not errors,errors
 assert set(requests)=={url,"https://localhost/"},requests
 print('PASS reset, invalid data, storage denial, no external requests')
 b.close()
