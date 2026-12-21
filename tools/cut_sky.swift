import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers

// usage: sky <in image> <out fg png> [localTol=7] [gradMax=26] [modelTol=38] [truth fg png | -] [jump=0]
// Removes the sky: region-grows from the top edge over pixels that are smooth, change slowly
// from their neighbour, and look like the colours found in the top band. Keeps the rest.
let a = CommandLine.arguments
func load(_ path: String) -> (w: Int, h: Int, px: [UInt8]) {
    let src = CGImageSourceCreateWithURL(URL(fileURLWithPath: path) as CFURL, nil)!
    let img = CGImageSourceCreateImageAtIndex(src, 0, nil)!
    let w = img.width, h = img.height
    var px = [UInt8](repeating: 0, count: w * h * 4)
    let ctx = CGContext(data: &px, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                        space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    ctx.draw(img, in: CGRect(x: 0, y: 0, width: w, height: h))
    return (w, h, px)
}
let (w, h, px) = load(a[1])
let localTol = a.count > 3 ? Int(a[3])! : 7
let gradMax = a.count > 4 ? Int(a[4])! : 26
let modelTol = a.count > 5 ? Int(a[5])! : 38
let jump = a.count > 7 ? Int(a[7])! : 0
let n = w * h
@inline(__always) func lum(_ i: Int) -> Int { (Int(px[i*4]) * 54 + Int(px[i*4+1]) * 183 + Int(px[i*4+2]) * 19) >> 8 }
// light blur of luminance (3x3) then gradient, so JPEG noise doesn't read as texture
var L = [Int](repeating: 0, count: n)
for i in 0..<n { L[i] = lum(i) }
var grad = [Int](repeating: 0, count: n)
for y in 1..<(h-1) { for x in 1..<(w-1) {
    let i = y * w + x
    let gx = L[i+1] - L[i-1] + (L[i+1-w] - L[i-1-w] + L[i+1+w] - L[i-1+w]) / 2
    let gy = L[i+w] - L[i-w] + (L[i+w-1] - L[i-w-1] + L[i+w+1] - L[i-w+1]) / 2
    grad[i] = abs(gx) + abs(gy)
} }
// sky colour model: coarse histogram of the top band
let band = max(8, h / 9)
var hist = [Int](repeating: 0, count: 4096)
for i in 0..<(band * w) { hist[(Int(px[i*4]) >> 4) << 8 | (Int(px[i*4+1]) >> 4) << 4 | Int(px[i*4+2]) >> 4] += 1 }
var model: [(Int, Int, Int)] = []
for (k, c) in hist.enumerated() where c > band * w / 400 { model.append(((k >> 8) * 16 + 8, ((k >> 4) & 15) * 16 + 8, (k & 15) * 16 + 8)) }
@inline(__always) func nearModel(_ i: Int) -> Bool {
    let r = Int(px[i*4]), g = Int(px[i*4+1]), b = Int(px[i*4+2])
    for m in model { if abs(r - m.0) + abs(g - m.1) + abs(b - m.2) < modelTol { return true } }
    return false
}
var sky = [Bool](repeating: false, count: n)
var queue = [Int](); queue.reserveCapacity(n)
for x in 0..<w { sky[x] = true; queue.append(x) }
var head = 0
while head < queue.count {
    let i = queue[head]; head += 1
    let x = i % w, y = i / w
    for (dx, dy) in [(1,0),(-1,0),(0,1),(0,-1)] {
        let nx = x + dx, ny = y + dy
        if nx < 0 || ny < 0 || nx >= w || ny >= h { continue }
        let j = ny * w + nx
        if sky[j] { continue }
        let d = abs(Int(px[j*4]) - Int(px[i*4])) + abs(Int(px[j*4+1]) - Int(px[i*4+1])) + abs(Int(px[j*4+2]) - Int(px[i*4+2]))
        if grad[j] <= gradMax && d <= localTol && nearModel(j) { sky[j] = true; queue.append(j); continue }
        // Thin things in front of the sky (overhead wires): step over up to `jump` pixels when sky continues behind.
        if jump > 0 { for k in 2...jump {
            let fx = x + dx * k, fy = y + dy * k
            if fx < 0 || fy < 0 || fx >= w || fy >= h { break }
            let f = fy * w + fx
            if sky[f] { break }
            let df = abs(Int(px[f*4]) - Int(px[i*4])) + abs(Int(px[f*4+1]) - Int(px[i*4+1])) + abs(Int(px[f*4+2]) - Int(px[i*4+2]))
            if grad[f] <= gradMax && df <= localTol * 3 && nearModel(f) {
                for m in 1...k { sky[(y + dy * m) * w + x + dx * m] = true }
                queue.append(f); break
            }
        } }
    }
}
// clean up: majority filter (radius r) a few times closes pinholes in the sky and removes specks
func majority(_ m: [Bool], _ r: Int) -> [Bool] {
    var integ = [Int32](repeating: 0, count: (w + 1) * (h + 1))
    for y in 0..<h { var row: Int32 = 0; for x in 0..<w { row += m[y*w+x] ? 1 : 0; integ[(y+1)*(w+1)+x+1] = integ[y*(w+1)+x+1] + row } }
    var out = m
    for y in 0..<h { for x in 0..<w {
        let x0 = max(0, x - r), x1 = min(w, x + r + 1), y0 = max(0, y - r), y1 = min(h, y + r + 1)
        let s = integ[y1*(w+1)+x1] - integ[y0*(w+1)+x1] - integ[y1*(w+1)+x0] + integ[y0*(w+1)+x0]
        out[y*w+x] = Int(s) * 2 > (x1 - x0) * (y1 - y0)
    } }
    return out
}
sky = majority(majority(sky, 3), 2)
// keep only sky connected to the top, and only foreground connected to the bottom
func flood(_ seedRow: Int, _ want: Bool) -> [Bool] {
    var seen = [Bool](repeating: false, count: n); var q = [Int]()
    for x in 0..<w { let i = seedRow * w + x; if sky[i] == want { seen[i] = true; q.append(i) } }
    var hd = 0
    while hd < q.count { let i = q[hd]; hd += 1; let x = i % w, y = i / w
        for (dx, dy) in [(1,0),(-1,0),(0,1),(0,-1)] { let nx = x + dx, ny = y + dy
            if nx < 0 || ny < 0 || nx >= w || ny >= h { continue }
            let j = ny * w + nx; if !seen[j] && sky[j] == want { seen[j] = true; q.append(j) } } }
    return seen
}
let fgConnected = flood(h - 1, false)
for i in 0..<n where !sky[i] && !fgConnected[i] { sky[i] = true }      // floating specks → sky
let skyConnected = flood(0, true)
for i in 0..<n where sky[i] && !skyConnected[i] { sky[i] = false }     // enclosed holes → foreground
// alpha: 0 in the sky, feathered over ~2 px at the edge
var alpha = [Float](repeating: 0, count: n)
for i in 0..<n { alpha[i] = sky[i] ? 0 : 1 }
for _ in 0..<2 { var t = alpha
    for y in 1..<(h-1) { for x in 1..<(w-1) { let i = y*w+x
        t[i] = (alpha[i]*4 + alpha[i-1] + alpha[i+1] + alpha[i-w] + alpha[i+w]) / 8 } }
    alpha = t }
var out = [UInt8](repeating: 0, count: n * 4)
for i in 0..<n { let al = alpha[i]
    out[i*4] = UInt8(Float(px[i*4]) * al); out[i*4+1] = UInt8(Float(px[i*4+1]) * al); out[i*4+2] = UInt8(Float(px[i*4+2]) * al); out[i*4+3] = UInt8(al * 255) }
let octx = CGContext(data: &out, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                     space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
let dest = CGImageDestinationCreateWithURL(URL(fileURLWithPath: a[2]) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(dest, octx.makeImage()!, nil); CGImageDestinationFinalize(dest)
let skyShare = Double(sky.filter { $0 }.count) / Double(n)
var msg = String(format: "sky %.1f%%", skyShare * 100)
if a.count > 6 && a[6] != "-" { let t = load(a[6]); var inter = 0, uni = 0
    for i in 0..<n { let tf = t.px[i*4+3] > 127, mf = !sky[i]; if tf && mf { inter += 1 }; if tf || mf { uni += 1 } }
    msg += String(format: "  IoU vs existing %.3f", Double(inter) / Double(uni)) }
print(msg)
