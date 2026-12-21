"""Assemble a separate LOCAL isim target; never edit the product files. No fake HypouShared module."""
from pathlib import Path
import sys
here=Path(__file__).resolve().parent; k=here.parents[2]
stage=Path(sys.argv[1]).resolve(); product=stage/'FourTabs'
read=lambda p:(k/p).read_text()
def once(s,a,b):
    if s.count(a)!=1:raise ValueError('Pilot entry point changed; review the source mapping')
    return s.replace(a,b)
explore=read('feature-explore/qa/apple/visual-pilot/ExploreVisualPilotApp.swift')
explore=once(explore,"@main struct ExploreVisualPilotApp: App {\n    var body: some Scene { WindowGroup { ExploreVisualPilot() } }\n}\n","")
explore=once(explore,"private struct ExploreVisualPilot: View","struct ExploreVisualPilot: View")
market=read('feature-market/qa/ios-review-pilot/MarketReviewPilot.swift')
market=once(market,"@main struct MarketReviewPilot:App {\n    var body:some Scene {WindowGroup {MarketReviewPilotView()} }\n}\n","")
chat=once(read('feature-comms/qa/ios-preview/ContentView.swift'),"struct ContentView:View","struct CommsPilotView:View")
leaves=['iosApp/HypouTabShell.swift','iosApp/HypouPreviewWelcome.swift','iosApp/Features/Explore/ExplorePresentation.swift',
        'iosApp/Features/Market/MarketReviewContent.swift','iosApp/Features/Comms/CallPanel.swift','iosApp/Features/Account/AccountScreen.swift']
(product/'ContentView.swift').write_text('\n'.join([read(p) for p in leaves]+[explore,market,chat]))
(product/'FourTabsApp.swift').write_text((here/'FourTabsPilot.swift').read_text())
pbx=stage/'FourTabs.xcodeproj/project.pbxproj'; text=pbx.read_text()
if 'SWIFT_VERSION = 5.0;' not in text:raise ValueError('isim template not recognized')
pbx.write_text(text.replace('SWIFT_VERSION = 5.0;','SWIFT_VERSION = 5.0; OTHER_SWIFT_FLAGS = "-D HYPOU_CLEANROOM -D HYPOU_ISIM -D DEBUG";'))
(stage/'FourTabsUITests/FourTabsUITests.swift').write_text((here/'FourTabJourney.swift.in').read_text())
