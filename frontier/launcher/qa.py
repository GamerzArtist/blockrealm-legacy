from pathlib import Path
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from threading import Thread
import functools, json
from playwright.sync_api import sync_playwright

root=Path(__file__).resolve().parent
out=Path("launcher-qa")
out.mkdir(exist_ok=True)
server=ThreadingHTTPServer(("127.0.0.1",0),functools.partial(SimpleHTTPRequestHandler,directory=str(root)))
Thread(target=server.serve_forever,daemon=True).start()
url=f"http://127.0.0.1:{server.server_port}/index.html"
errors=[]
with sync_playwright() as pw:
    b=pw.chromium.launch(args=["--no-sandbox","--use-gl=angle","--use-angle=swiftshader","--enable-unsafe-swiftshader","--disable-dev-shm-usage"])
    ctx=b.new_context(viewport={"width":1000,"height":640},has_touch=True,is_mobile=True,device_scale_factor=1)
    p=ctx.new_page()
    p.on("pageerror",lambda e:errors.append(str(e)))
    p.goto(url,wait_until="domcontentloaded",timeout=45000)
    p.wait_for_function("window.VoxelForge?.tests?.length===17",timeout=30000)
    tests=p.evaluate("VoxelForge.tests")
    assert all(t["pass"] for t in tests),tests
    print("startup checks passed",flush=True)
    p.click("#continue")
    p.wait_for_function("!document.querySelector('#fr-continue').disabled")
    p.wait_for_function("[...VoxelForge.world.chunks.values()].filter(c=>c.ready).length>=9",timeout=90000)
    p.screenshot(path=str(out/"launcher.png"),animations="disabled",timeout=30000)
    p.locator(".fr-nav [data-dest=profile]").click()
    p.fill("#fr-name","Pathfinder")
    p.locator("#fr-colors button").nth(2).click()
    p.locator("#fr-profileform button[type=submit]").click()
    assert p.locator("#fr-avatar").inner_text()=="P"
    p.locator(".fr-nav [data-dest=launcher]").click()
    p.wait_for_function("!document.querySelector('#fr-continue').disabled")
    p.click("#fr-continue")
    p.wait_for_selector("#screen-create:not(.hidden)")
    p.fill("#worldname","Echo QA")
    p.fill("#seed","lightforge-261")
    p.locator("#mode").locator("..").locator(".echo-trigger").click()
    p.locator("#mode").locator("..").get_by_role("option",name="Creative",exact=True).click()
    assert p.locator("#mode").input_value()=="creative"
    p.locator("#createform button[type=submit]").click()
    p.wait_for_function("VoxelForge.engine.menus.screen==='game'",timeout=120000)
    assert p.evaluate("VoxelForge.player.mode")=="creative"
    assert p.evaluate("VoxelForge.renderer.g.getError()")==0
    c=ctx.new_cdp_session(p)
    r=p.locator("#stick").bounding_box()
    x=r["x"]+r["width"]/2
    y=r["y"]+r["height"]/2
    start=p.evaluate("({x:VoxelForge.player.x,z:VoxelForge.player.z,yaw:VoxelForge.player.yaw,pitch:VoxelForge.player.pitch})")
    def touch(t,points):
        c.send("Input.dispatchTouchEvent",{"type":t,"touchPoints":[{"x":a,"y":b,"id":i} for i,a,b in points]})
    touch("touchStart",[(1,x,y)])
    touch("touchMove",[(1,x,y-32)])
    touch("touchStart",[(1,x,y-32),(2,650,290)])
    touch("touchMove",[(1,x,y-32),(2,705,250)])
    p.wait_for_timeout(1000)
    mid=p.evaluate("({x:VoxelForge.player.x,z:VoxelForge.player.z,yaw:VoxelForge.player.yaw,pitch:VoxelForge.player.pitch,stick:VoxelForge.engine.input.stick,look:VoxelForge.engine.input.look?.id})")
    print("multi touch",start,mid,flush=True)
    assert mid["yaw"]>start["yaw"] and mid["pitch"]>start["pitch"],mid
    assert mid["stick"] is not None and mid["look"] is not None,mid
    assert abs(mid["x"]-start["x"])+abs(mid["z"]-start["z"])>.05,mid
    touch("touchEnd",[(2,705,250)])
    p.wait_for_timeout(300)
    released=p.evaluate("({look:VoxelForge.engine.input.look,stick:VoxelForge.engine.input.stick})")
    print("camera released independently",released,flush=True)
    assert released["look"] is None and released["stick"] is not None,released
    touch("touchEnd",[(1,x,y-32)])
    assert p.evaluate("VoxelForge.engine.input.stick===null")
    p.locator("#arm-view").click()
    assert p.evaluate("VoxelForge.engine.perspective") == 1
    p.locator("#arm-view").click()
    assert p.evaluate("VoxelForge.engine.perspective") == 2
    p.locator("#arm-view").click()
    assert p.evaluate("VoxelForge.engine.perspective") == 0
    p.evaluate("""()=>{const i=VoxelForge.inventory;i.slots[0]={id:134,n:1,dur:300};i.selected=0;}""")
    p.locator("#arm-swap").click()
    assert p.evaluate("VoxelForge.inventory.offhand.id") == 134
    p.locator("#arm-guard").click()
    p.evaluate("""()=>{const i=VoxelForge.inventory;i.slots[0]={id:132,n:1,dur:260};i.selected=0;}""")
    p.locator("#place").click()
    p.wait_for_function("VoxelForge.arrows.length>0",timeout=10000)
    p.evaluate("""()=>{const i=VoxelForge.inventory;i.slots[0]={id:106,n:1,dur:250};i.selected=0;}""")
    p.wait_for_timeout(1100)
    print("armory camera/offhand/bow controls passed",flush=True)
    p.screenshot(path=str(out/"game.png"),animations="disabled",timeout=30000)
    p.evaluate("VoxelForge.engine.pause()")
    p.locator("#echo-expedition").click()
    p.locator("#echo-enter").click()
    p.wait_for_function("VoxelForge.engine.menus.screen==='game'&&VoxelForge.world.dim==='echo'",timeout=120000)
    p.wait_for_function("VoxelForge.entities.list.some(e=>e.type===12)",timeout=30000)
    p.wait_for_function("VoxelForge.entities.list.some(e=>e.type===12&&e.echoWindup>0)",timeout=45000)
    p.screenshot(path=str(out/"echo.png"),animations="disabled",timeout=30000)
    print("echo encounter reached",flush=True)
    # Test the actual attack transaction: shield blocks hits; exposed core loses HP.
    checks=p.evaluate("""()=>{const boss=VoxelForge.entities.list.find(e=>e.type===12),hp=boss.hp;boss.echoWindup=8;VoxelForge.entities.attack(boss,VoxelForge.player);const shield=boss.hp===hp;boss.echoWindup=0;VoxelForge.entities.attack(boss,VoxelForge.player);return {shield,damage:boss.hp<hp};}""")
    assert checks["shield"] and checks["damage"],checks
    p.evaluate("VoxelForge.engine.pause()")
    p.click("#echo-expedition")
    p.click("#echo-return")
    p.wait_for_function("VoxelForge.engine.menus.screen==='game'&&VoxelForge.world.dim==='surface'",timeout=120000)
    p.evaluate("VoxelForge.engine.pause()")
    assert p.evaluate("VoxelForge.engine.save()")
    p.evaluate("VoxelForge.engine.quit()")
    p.wait_for_selector("#screen-launcher:not(.hidden)")
    p.wait_for_function("!document.querySelector('#fr-continue').disabled")
    assert "Echo QA" in p.locator("#fr-recent").inner_text()
    p.locator(".fr-nav [data-dest=worlds]").click()
    p.wait_for_selector(".worldcard")
    p.fill("#fr-search","not-found")
    assert p.locator(".worldcard:visible").count()==0
    p.fill("#fr-search","Echo")
    assert p.locator(".worldcard:visible").count()==1
    p.screenshot(path=str(out/"worlds.png"),animations="disabled",timeout=30000)
    p.set_viewport_size({"width":390,"height":844})
    p.locator(".fr-nav [data-dest=launcher]").click()
    p.wait_for_function("!document.querySelector('#fr-continue').disabled")
    p.screenshot(path=str(out/"mobile-launcher.png"),animations="disabled",timeout=30000)
    assert not errors,errors
    (out/"report.json").write_text(json.dumps({"startup":tests,"profile":True,"multitouch":{"before":start,"during":mid,"independent_release":True},"echo":True,"boss":checks,"camera_modes":True,"offhand":True,"bow":True,"return":True,"save":True,"world_search":True,"errors":errors},indent=2))
    b.close()
server.shutdown()
print("Echo Reach regression passed")
