import SwiftUI
import UIKit
import Network

@main
struct MobileCareDiagnosticsApp: App {
    var body: some Scene {
        WindowGroup { DiagnosticsView() }
    }
}

@MainActor
final class DeviceReport: ObservableObject {
    @Published var battery = "غير متاح"
    @Published var storage = "غير متاح"
    @Published var network = "جارٍ الفحص"
    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(label: "MobileCareDiagnostics.Network")
    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            let value = path.status != .satisfied ? "غير متصل" :
                path.usesInterfaceType(.wifi) ? "Wi-Fi" :
                path.usesInterfaceType(.cellular) ? "بيانات الهاتف" : "متصل"
            Task { @MainActor in self?.network = value }
        }
        monitor.start(queue: queue)
        refresh()
    }
    func refresh() {
        UIDevice.current.isBatteryMonitoringEnabled = true
        let value = UIDevice.current.batteryLevel
        battery = value >= 0 ? "\(Int((value * 100).rounded()))%" : "غير متاح"
        if let values = try? FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first?.resourceValues(forKeys: [.volumeAvailableCapacityKey, .volumeTotalCapacityKey]),
           let total = values.volumeTotalCapacity, let free = values.volumeAvailableCapacity {
            storage = String(format: "%.1f / %.1f GB", Double(free)/1_000_000_000, Double(total)/1_000_000_000)
        }
    }
    var text: String {
        "الشرماني تك — MobileCare Diagnostics\nالجهاز: \(UIDevice.current.model)\nالنظام: \(UIDevice.current.systemVersion)\nالبطارية: \(battery)\nالتخزين المتاح / الكلي: \(storage)\nالشبكة: \(network)"
    }
    deinit { monitor.cancel() }
}

struct DiagnosticsView: View {
    @StateObject private var report = DeviceReport()
    @State private var showColors = false
    @State private var colorIndex = 0
    @Environment(\.scenePhase) private var phase
    private let colors: [Color] = [.red, .green, .blue, .white, .black]
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 14) {
                        Image(systemName: "iphone.gen3.radiowaves.left.and.right")
                            .font(.largeTitle).foregroundStyle(.cyan)
                        VStack(alignment: .leading) {
                            Text("MobileCare Diagnostics").font(.title2.bold())
                            Text("الشرماني تك").foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical)
                    GroupBox("تقرير iPhone المحلي") {
                        VStack(alignment: .leading, spacing: 12) {
                            value("إصدار iOS", UIDevice.current.systemVersion)
                            value("البطارية", report.battery)
                            value("التخزين المتاح / الكلي", report.storage)
                            value("الشبكة", report.network)
                            Button { report.refresh() } label: { Label("تحديث التقرير", systemImage: "arrow.clockwise") }
                            ShareLink(item: report.text) { Label("مشاركة تقرير التشخيص", systemImage: "square.and.arrow.up") }
                        }.frame(maxWidth: .infinity, alignment: .leading)
                    }
                    GroupBox("اختبار الشاشة") {
                        VStack(alignment: .leading) {
                            Text("بدّل بين الألوان للتحقق بصريًا من الشاشة. لا يُثبت الاختبار سلامة كل البكسلات.")
                                .font(.footnote).foregroundStyle(.secondary)
                            Button { colorIndex = 0; showColors = true } label: { Label("بدء اختبار الألوان", systemImage: "rectangle.on.rectangle") }.buttonStyle(.borderedProminent).tint(.teal)
                        }
                    }
                    GroupBox("الدعم الرسمي") {
                        VStack(alignment: .leading, spacing: 12) {
                            Text("لا يتجاوز التطبيق قفل iOS ولا يتحكم بالتطبيقات الأخرى. مشاركة التقرير اختيارية.")
                                .font(.footnote).foregroundStyle(.secondary)
                            Link("دعم iPhone من Apple", destination: URL(string:"https://support.apple.com/iphone")!)
                            Link("واتساب الشرماني تك", destination: URL(string:"https://wa.me/966547435058")!)
                            Text("Snapchat / TikTok: br_7720").font(.footnote)
                        }.frame(maxWidth: .infinity, alignment: .leading)
                    }
                }.padding()
            }.navigationTitle("مختبر الجهاز")
                .onChange(of: phase) { newPhase in if newPhase == .active { report.refresh() } }
        }.environment(\.layoutDirection,.rightToLeft)
            .fullScreenCover(isPresented: $showColors) {
                ZStack(alignment: .bottom) {
                    colors[colorIndex].ignoresSafeArea()
                    VStack {
                        Text("اللون \(colorIndex + 1) / \(colors.count)")
                        Button("اللون التالي") {
                            if colorIndex + 1 < colors.count { colorIndex += 1 } else { showColors = false }
                        }.buttonStyle(.borderedProminent)
                        Button("إنهاء الاختبار") { showColors = false }
                    }.padding().background(.ultraThickMaterial, in: RoundedRectangle(cornerRadius: 20)).padding()
                }
            }
    }
    private func value(_ label: String, _ value: String) -> some View {
        HStack { Text(label).foregroundStyle(.secondary); Spacer(); Text(value).bold() }
    }
}
