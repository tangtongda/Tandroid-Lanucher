import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers
// usage: matte <in> <out fg png> <solidY 0..1> [lo=18] [hi=60] [mode=bright|dark] [minY=0] [pct]
// Soft cut-out for a lit subject on a dark sky (bright), or a dark subject on a light sky (dark):
// alpha follows how far a pixel is from that row's sky level, so edges fade instead of stair-stepping.
// Below solidY everything is kept (feathered over 3 % of the height).
let a = CommandLine.arguments
let src = CGImageSourceCreateWithURL(URL(fileURLWithPath: a[1]) as CFURL, nil)!
let im = CGImageSourceCreateImageAtIndex(src, 0, nil)!
let w = im.width, h = im.height, n = w * h
var px = [UInt8](repeating: 0, count: n * 4)
let ctx = CGContext(data: &px, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
ctx.draw(im, in: CGRect(x: 0, y: 0, width: w, height: h))
let solidY = Float(a[3])!, lo = a.count > 4 ? Float(a[4])! : 18, hi = a.count > 5 ? Float(a[5])! : 60
let dark = a.count > 6 && a[6] == "dark"
let minY = a.count > 7 ? Float(a[7])! : 0
let pct = a.count > 8 ? Float(a[8])! : (dark ? 0.75 : 0.3)
var v = [Float](repeating: 0, count: n)
for i in 0..<n { let r = Float(px[i*4]), g = Float(px[i*4+1]), b = Float(px[i*4+2]); v[i] = dark ? (r*0.3 + g*0.59 + b*0.11) : max(r, max(g, b)) }
// sky level per row: a low (bright mode) or high (dark mode) percentile, smoothed down the rows
var row = [Float](repeating: 0, count: h)
for y in 0..<h { var s = Array(v[(y*w)..<((y+1)*w)]); s.sort(); row[y] = s[Int(Float(w) * pct)] }
var rs = row; for y in 0..<h { var acc: Float = 0, c: Float = 0; for k in max(0, y-12)...min(h-1, y+12) { acc += row[k]; c += 1 }; rs[y] = acc / c }
func smooth(_ e0: Float, _ e1: Float, _ x: Float) -> Float { let t = min(max((x - e0) / (e1 - e0), 0), 1); return t * t * (3 - 2 * t) }
func blur(_ m: [Float], _ r: Int) -> [Float] {
    var t = [Float](repeating: 0, count: n), o = [Float](repeating: 0, count: n)
    for y in 0..<h { var acc: Float = 0; for x in -r..<w { if x + r < w { acc += m[y*w + x + r] }; if x - r - 1 >= 0 { acc -= m[y*w + x - r - 1] }; if x >= 0 { t[y*w+x] = acc / Float(min(w-1, x+r) - max(0, x-r) + 1) } } }
    for x in 0..<w { var acc: Float = 0; for y in -r..<h { if y + r < h { acc += t[(y+r)*w + x] }; if y - r - 1 >= 0 { acc -= t[(y-r-1)*w + x] }; if y >= 0 { o[y*w+x] = acc / Float(min(h-1, y+r) - max(0, y-r) + 1) } } }
    return o
}
var m = [Float](repeating: 0, count: n)
for y in 0..<h { for x in 0..<w { let i = y*w+x; m[i] = smooth(lo, hi, dark ? rs[y] - v[i] : v[i] - rs[y]) } }
let density = blur(m, 4)                                   // stars and noise are lonely, a tower is not
for i in 0..<n { m[i] *= smooth(0.06, 0.22, density[i]) }
let soft = blur(m, 1)
var alpha = [Float](repeating: 0, count: n)
for y in 0..<h { let fy = Float(y) / Float(h); let t = smooth(solidY - 0.015, solidY + 0.015, fy), top = smooth(minY, minY + 0.03, fy)
    for x in 0..<w { let i = y*w+x; alpha[i] = max(min(max(m[i], soft[i] * 1.5), 1) * top, t) } }
var out = [UInt8](repeating: 0, count: n * 4)
for i in 0..<n { let al = alpha[i]; out[i*4] = UInt8(Float(px[i*4]) * al); out[i*4+1] = UInt8(Float(px[i*4+1]) * al); out[i*4+2] = UInt8(Float(px[i*4+2]) * al); out[i*4+3] = UInt8(al * 255) }
let octx = CGContext(data: &out, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
let d = CGImageDestinationCreateWithURL(URL(fileURLWithPath: a[2]) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(d, octx.makeImage()!, nil); CGImageDestinationFinalize(d)
