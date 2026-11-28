from pathlib import Path
from playwright.sync_api import sync_playwright
import json
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
import functools

root=Path("frontier/launcher").resolve()
out=Path("launcher-qa")
out.mkdir(exist_ok=True)
server=ThreadingHTTPServer(("127.0.0.1",0),functools.partial(SimpleHTTPRequestHandler,directory=str(root)))
Thread(target=server.serve_forever,daemon=True).start()
url=f"http://127.0.0.1:{server.server_port}/index.html"
errors=[]
with sync_playwright() as p:
    browser=p.chromium.launch(args=["--no-sandbox","--use-gl=angle","--use-angle=swiftshader","--enable-unsafe-swiftshader","--disable-dev-shm-usage"])
    page=browser.new_page(viewport={"width":1200,"height":720})
    page.on("pageerror",lambda error:errors.append(str(error)))
    page.on("console",lambda msg:errors.append(msg.text) if msg.type=="error" else None)
    page.goto(url,wait_until="domcontentloaded",timeout=45000)
    page.wait_for_function("window.VoxelForge?.tests?.length===14",timeout=30000)
    tests=page.evaluate("VoxelForge.tests")
    assert all(t["pass"] for t in tests),tests
    page.click("#continue")
    page.wait_for_function("!document.querySelector('#fr-continue').disabled")
    page.wait_for_function("[...VoxelForge.world.chunks.values()].filter(c=>c.ready).length>=9",timeout=90000)
    page.screenshot(path=str(out/"launcher.png"),animations="disabled",timeout=30000)
    page.locator(".fr-nav [data-dest=profile]").click()
    page.fill("#fr-name","Pathfinder")
    page.locator("#fr-colors button").nth(2).click()
    page.locator("#fr-profileform button[type=submit]").click()
    assert page.locator("#fr-avatar").inner_text()=="P"
    assert page.evaluate("JSON.parse(localStorage.getItem('BlockRealm.Frontier.profile')).name")=="Pathfinder"
    page.screenshot(path=str(out/"profile.png"),animations="disabled",timeout=30000)
    page.locator(".fr-nav [data-dest=launcher]").click()
    page.wait_for_function("!document.querySelector('#fr-continue').disabled")
    page.click("#fr-continue")
    page.wait_for_selector("#screen-create:not(.hidden)")
    page.fill("#worldname","Frontier QA")
    page.fill("#seed","lightforge-261")
    page.select_option("#mode","creative")
    page.locator("#createform button[type=submit]").click()
    page.wait_for_function("VoxelForge.engine.menus.screen==='game'",timeout=120000)
    assert page.evaluate("VoxelForge.player.mode")=="creative"
    assert page.evaluate("VoxelForge.renderer.g.getError()")==0
    page.screenshot(path=str(out/"game.png"),animations="disabled",timeout=30000)
    page.evaluate("VoxelForge.engine.pause()")
    page.wait_for_selector("#screen-pause:not(.hidden)")
    assert page.evaluate("VoxelForge.engine.save()")
    page.evaluate("VoxelForge.engine.quit()")
    page.wait_for_selector("#screen-launcher:not(.hidden)")
    page.wait_for_function("!document.querySelector('#fr-continue').disabled")
    assert "Frontier QA" in page.locator("#fr-recent").inner_text()
    page.locator(".fr-nav [data-dest=worlds]").click()
    page.wait_for_selector(".worldcard")
    page.fill("#fr-search","not-found")
    assert page.locator(".worldcard:visible").count()==0
    page.fill("#fr-search","Frontier")
    assert page.locator(".worldcard:visible").count()==1
    page.select_option("#fr-modefilter","survival")
    assert page.locator(".worldcard:visible").count()==0
    page.select_option("#fr-modefilter","creative")
    assert page.locator(".worldcard:visible").count()==1
    page.screenshot(path=str(out/"worlds.png"),animations="disabled",timeout=30000)
    page.set_viewport_size({"width":390,"height":844})
    page.locator(".fr-nav [data-dest=launcher]").click()
    page.wait_for_function("!document.querySelector('#fr-continue').disabled")
    page.screenshot(path=str(out/"mobile-launcher.png"),animations="disabled",timeout=30000)
    assert not errors,errors
    (out/"report.json").write_text(json.dumps({"startup":tests,"profile":True,"world_creation":True,"save":True,"world_search":True,"mode_filter":True,"console_errors":errors},indent=2))
    browser.close()
server.shutdown()
print("Frontier launcher regression passed")
