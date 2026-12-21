import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers
// usage: soften <picture> <mask png (its alpha is used)> <out fg png> [radius=2]
// Re-cuts <picture> with a feathered version of an existing hard cut-out's alpha.
let a = CommandLine.arguments
func load(_ p: String) -> (Int, Int, [UInt8]) {
    let im = CGImageSourceCreateImageAtIndex(CGImageSourceCreateWithURL(URL(fileURLWithPath: p) as CFURL, nil)!, 0, nil)!
    var px = [UInt8](repeating: 0, count: im.width * im.height * 4)
    let c = CGContext(data: &px, width: im.width, height: im.height, bitsPerComponent: 8, bytesPerRow: im.width * 4, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    c.draw(im, in: CGRect(x: 0, y: 0, width: im.width, height: im.height)); return (im.width, im.height, px)
}
let (w, h, px) = load(a[1]); let (_, _, mk) = load(a[2]); let n = w * h, r = a.count > 4 ? Int(a[4])! : 2
var m = [Float](repeating: 0, count: n); for i in 0..<n { m[i] = mk[i*4+3] > 127 ? 1 : 0 }
func blur(_ s: [Float]) -> [Float] { var t = s, o = s
    for y in 0..<h { for x in 0..<w { var acc: Float = 0, c: Float = 0; for k in max(0, x-r)...min(w-1, x+r) { acc += s[y*w+k]; c += 1 }; t[y*w+x] = acc / c } }
    for y in 0..<h { for x in 0..<w { var acc: Float = 0, c: Float = 0; for k in max(0, y-r)...min(h-1, y+r) { acc += t[k*w+x]; c += 1 }; o[y*w+x] = acc / c } }
    return o }
m = blur(blur(m))
var out = [UInt8](repeating: 0, count: n * 4)
for i in 0..<n { let t = min(max((m[i] - 0.15) / 0.7, 0), 1), al = t * t * (3 - 2 * t)
    out[i*4] = UInt8(Float(px[i*4]) * al); out[i*4+1] = UInt8(Float(px[i*4+1]) * al); out[i*4+2] = UInt8(Float(px[i*4+2]) * al); out[i*4+3] = UInt8(al * 255) }
let oc = CGContext(data: &out, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
let d = CGImageDestinationCreateWithURL(URL(fileURLWithPath: a[3]) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(d, oc.makeImage()!, nil); CGImageDestinationFinalize(d)
