#!/usr/bin/env python3
"""Create a separate project to typecheck the optional voice SDK. Never changes the default project
or enables staging/voice. Run on a Mac with an Apple SDK before independently enabling staging."""
from pathlib import Path

root=Path(__file__).resolve().parent.parent
source=root/'HypouKMP.xcodeproj'
target=root/'HypouKMP-VoiceStaging.xcodeproj'

def prepare(text):
    def one(old,new,value):
        if value.count(old)!=1: raise ValueError("Project layout changed")
        return value.replace(old,new,1)
    ids=('A40000000000000000000001','A40000000000000000000002','A40000000000000000000003')
    if any(i in text for i in ids): raise ValueError("Duplicate project identifiers")
    package,product,build=ids
    insertion='\n'.join([
        f'\t\t{package} = {{ isa = XCLocalSwiftPackageReference; relativePath = "../../native-ios/Features/Comms/Adapters/LiveKitRooms"; }};',
        f'\t\t{product} = {{ isa = XCSwiftPackageProductDependency; package = {package}; productName = HypouLiveKitRooms; }};',
        f'\t\t{build} = {{ isa = PBXBuildFile; productRef = {product}; }};',
    ])
    anchor='\t\t00000000000000000000005F = { isa = PBXBuildFile; productRef = 00000000000000000000005E; };'
    text=one(anchor,anchor+'\n'+insertion,text)
    for old,new in [
        ('packageReferences = (00000000000000000000005A, 00000000000000000000005D, );',f'packageReferences = (00000000000000000000005A, 00000000000000000000005D, {package}, );'),
        ('packageProductDependencies = (00000000000000000000005B, 00000000000000000000005E, );',f'packageProductDependencies = (00000000000000000000005B, 00000000000000000000005E, {product}, );'),
        ('files = (00000000000000000000005C, 00000000000000000000005F, );',f'files = (00000000000000000000005C, 00000000000000000000005F, {build}, );')
    ]: text=one(old,new,text)
    flag='SWIFT_ACTIVE_COMPILATION_CONDITIONS = "$(inherited) HYPOU_BRAND_VISUAL";'
    lines=text.splitlines(keepends=True)
    match=[i for i,line in enumerate(lines) if '000000000000000000000013 = { isa = XCBuildConfiguration;' in line and 'name = Debug;' in line]
    if len(match)!=1: raise ValueError("Debug target changed")
    lines[match[0]]=one(flag,'SWIFT_ACTIVE_COMPILATION_CONDITIONS = "$(inherited) HYPOU_BRAND_VISUAL HYPOU_STAGING_VOICE_ADAPTER";',lines[match[0]])
    return ''.join(lines)

if __name__=="__main__":
    if target.exists(): raise SystemExit("Refusing to replace the existing voice staging project.")
    output=prepare((source/'project.pbxproj').read_text())
    scheme=Path('xcshareddata/xcschemes/HypouKMP.xcscheme')
    content=(source/scheme).read_text()
    if 'container:HypouKMP.xcodeproj' not in content: raise SystemExit("Scheme layout changed.")
    (target/scheme).parent.mkdir(parents=True)
    (target/'project.pbxproj').write_text(output)
    (target/scheme).write_text(content.replace('container:HypouKMP.xcodeproj','container:HypouKMP-VoiceStaging.xcodeproj').replace('buildForArchiving="YES"','buildForArchiving="NO"'))
    print('Created isolated DEBUG SDK project; staging and call enrollment remain OFF.')
