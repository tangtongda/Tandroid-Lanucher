import Foundation
import CoreGraphics
import CoreText
import ImageIO
import UniformTypeIdentifiers
// usage: compose <bg> <fg|-> <cx> <cy> <out.png> [HH:mm]  — bg, big clock, fg: what the launcher draws
let a = CommandLine.arguments
func img(_ p: String) -> CGImage? { CGImageSourceCreateWithURL(URL(fileURLWithPath: p) as CFURL, nil).flatMap { CGImageSourceCreateImageAtIndex($0, 0, nil) } }
let bg = img(a[1])!, W = 1920, H = 1080
let cx = Double(a[3])!, cy = Double(a[4])!, time = a.count > 6 ? a[6] : "18:12"
let ctx = CGContext(data: nil, width: W, height: H, bitsPerComponent: 8, bytesPerRow: 0, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
ctx.draw(bg, in: CGRect(x: 0, y: 0, width: W, height: H))
func line(_ s: String, _ size: CGFloat, _ weight: String) -> (CTLine, CGFloat) {
    let font = CTFontCreateWithName(weight as CFString, size, nil)
    let attr = [kCTFontAttributeName: font, kCTForegroundColorAttributeName: CGColor(red: 1, green: 1, blue: 1, alpha: 0.92)] as CFDictionary
    let l = CTLineCreateWithAttributedString(CFAttributedStringCreate(nil, s as CFString, attr)!)
    return (l, CGFloat(CTLineGetTypographicBounds(l, nil, nil, nil)))
}
let digits: CGFloat = 0.24 * 1080, dateSize: CGFloat = 0.035 * 1080
let (dl, dw) = line("12月21日 星期一 · 小雨 7°", dateSize, "PingFangSC-Semibold")
let (tl, tw) = line(time, digits, "HelveticaNeue-Bold")
let dateH = dateSize * 1.35, blockH = dateH + digits
let top = max(CGFloat(H) * cy - blockH / 2, 40)           // from the top edge, like the app's clamp
let xc = CGFloat(W) * cx
ctx.textPosition = CGPoint(x: xc - dw / 2, y: CGFloat(H) - top - dateSize); CTLineDraw(dl, ctx)
ctx.textPosition = CGPoint(x: xc - tw / 2, y: CGFloat(H) - top - dateH - digits * 0.86); CTLineDraw(tl, ctx)
if a[2] != "-", let fg = img(a[2]) { ctx.draw(fg, in: CGRect(x: 0, y: 0, width: W, height: H)) }
// the launcher's tiles start around 66 % down: mark it
ctx.setStrokeColor(CGColor(red: 1, green: 0.3, blue: 0.3, alpha: 0.6)); ctx.setLineWidth(2)
ctx.stroke(CGRect(x: 80, y: 0, width: 1760, height: CGFloat(H) * 0.34))
let d = CGImageDestinationCreateWithURL(URL(fileURLWithPath: a[5]) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(d, ctx.makeImage()!, nil); CGImageDestinationFinalize(d)
