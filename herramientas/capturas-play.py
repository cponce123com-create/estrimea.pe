import subprocess, time, xml.etree.ElementTree as ET, re, os, sys
app="pe.botonera.live.chat"
def adb(*args):
    return subprocess.run(["adb",*args],capture_output=True,check=True).stdout
def snap(name):
    time.sleep(3)
    open("pantallas/"+name+".png","wb").write(adb("exec-out","screencap","-p"))
def tap(text):
    adb("shell","uiautomator","dump","/sdcard/ui.xml")
    data=adb("shell","cat","/sdcard/ui.xml").decode()
    for node in ET.fromstring(data[data.index("<?xml"):]).iter("node"):
        value=node.get("text","")+" "+node.get("content-desc","")
        if text.lower() in value.lower():
            nums=list(map(int,re.findall(r"\d+",node.get("bounds",""))))
            if len(nums)==4 and nums[2]>nums[0] and nums[3]>nums[1]:
                adb("shell","input","tap",str((nums[0]+nums[2])//2),str((nums[1]+nums[3])//2))
                time.sleep(5)
                return True
    return False
for _ in range(5):
    if tap("Close app") or tap("Wait"):
        time.sleep(3)
    else:
        break
if "--inicio" in sys.argv:
    snap("01-inicio")
    sys.exit(0)
for index,name in enumerate(["Sonidos","Voces","Más"]):
    adb("shell","am","force-stop",app)
    adb("shell","am","start","-W","-n",app+"/.MainActivity")
    time.sleep(6)
    if tap(name):
        snap("%02d-%s"%(index+2,name.replace("á","a")))
    else:
        print("No se encontró la sección",name)
