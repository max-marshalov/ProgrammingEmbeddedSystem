from pathlib import Path
import json, urllib.request, hashlib

folder=Path('research/runs/luch-gdb-integration-b64a7f/temp')
items=[
('llvm23-arm-exception','https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/lib/CodeGen/AsmPrinter/ARMException.cpp'),
('llvm23-debug-c-api','https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/include/llvm-c/DebugInfo.h'),
('llvm23-debug-doc','https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-23.1.0/llvm/docs/SourceLevelDebugging.md')]
results=[]
for name,url in items:
    try:
        req=urllib.request.Request(url,headers={'User-Agent':'GDB-spec-research/1.0'})
        with urllib.request.urlopen(req,timeout=20) as response:
            data=response.read()
            path=folder/(name+'.source.txt')
            path.write_bytes(data)
            results.append({'url':url,'status':response.status,'path':str(path),'sha256':hashlib.sha256(data).hexdigest(),'bytes':len(data)})
    except Exception as error:
        results.append({'url':url,'error':type(error).__name__+': '+str(error)})
(folder/'gap-arm-http-results.json').write_text(json.dumps(results,indent=2)+'\n',encoding='utf-8')
print(json.dumps(results,indent=2))
