import Testing
@testable import FormulaEngine
@testable import FormulaExMachinaKit

@Suite("FormulaExMachinaKit Tests")
struct FormulaExMachinaKitTests {
    let catalog = FormulaCatalog.shared
    let service = CalculationService.shared

    @Test("S-201: Formelkatalog enthält Kategorien und Basisformeln")
    func testCatalogStructure() {
        #expect(!catalog.categories.isEmpty)
        #expect(!catalog.formulas.isEmpty)
        #expect(catalog.formulas.count >= 8)

        let newton = catalog.find(id: "phys_dyn_newton2")
        #expect(newton != nil)
        #expect(newton?.name == "2. Newtonsches Axiom (Grundgesetz)")
    }

    @Test("S-103 & S-104: Berechnung von F = m * a umgestellt nach m mit Einheitenumrechnung")
    func testNewtonCalculationWithUnits() throws {
        guard let formula = catalog.find(id: "phys_dyn_newton2") else {
            Issue.record("Formel nicht gefunden")
            return
        }

        // F = 2 kN (2000 N), a = 10 m/s² => m = 200 kg
        let output = try service.calculate(
            formula: formula,
            targetVariable: "m",
            rawInputs: ["F": 2.0, "a": 10.0],
            inputUnits: ["F": "kN", "a": "m/s²"],
            targetUnit: "kg"
        )

        #expect(output.targetVariable == "m")
        #expect(output.resultValue == 200.0)
        #expect(output.resultUnit == "kg")
        #expect(!output.steps.isEmpty)
    }

    @Test("S-103: Berechnung von v = v0 + a * t umgestellt nach a")
    func testKinematicsCalculation() throws {
        guard let formula = catalog.find(id: "phys_kin_accel") else {
            Issue.record("Formel nicht gefunden")
            return
        }

        // v = 100 km/h, v0 = 0 km/h, t = 10 s => a = 2.777777... m/s²
        let output = try service.calculate(
            formula: formula,
            targetVariable: "a",
            rawInputs: ["v": 108.0, "v0": 0.0, "t": 10.0],
            inputUnits: ["v": "km/h", "v0": "km/h", "t": "s"],
            targetUnit: "m/s²"
        )

        #expect(output.targetVariable == "a")
        // 108 km/h = 30 m/s; a = 30 / 10 = 3 m/s²
        #expect(abs(output.resultValue - 3.0) < 1e-4)
    }

    @Test("S-202: Formelsuche nach Stichworten")
    func testFormulaSearch() {
        let resultsNewton = catalog.search(query: "Newton")
        #expect(!resultsNewton.isEmpty)

        let resultsOhm = catalog.search(query: "Ohm")
        #expect(!resultsOhm.isEmpty)

        let resultsVar = catalog.search(query: "Spannung")
        #expect(!resultsVar.isEmpty)
    }

    @Test("S-204: Lokalisierung & Sprachumschaltung für 130 Sprachen")
    func testLocalizationService() {
        let l10n = LocalizationService.shared
        let registry = LanguageRegistry.shared

        #expect(registry.languages.count == 130)

        // Deutsch
        #expect(l10n.string(for: .disciplines, languageCode: "de") == "Fachgebiete")
        #expect(l10n.string(for: .rearrangeFor, languageCode: "de") == "Formel umstellen nach:")

        // Englisch
        #expect(l10n.string(for: .disciplines, languageCode: "en") == "Disciplines")
        #expect(l10n.string(for: .rearrangeFor, languageCode: "en") == "Solve formula for:")

        // Spanisch
        #expect(l10n.string(for: .disciplines, languageCode: "es") == "Disciplinas")

        // Französisch
        #expect(l10n.string(for: .disciplines, languageCode: "fr") == "Disciplines")

        // Chinesisch
        #expect(l10n.string(for: .disciplines, languageCode: "zh") == "学科门类")

        // Fallback für jede der 130 Sprachen existiert sauber
        for lang in registry.languages {
            let val = l10n.string(for: .disciplines, languageCode: lang.code)
            #expect(!val.isEmpty)
        }
    }

    @Test("S-205: Goldener Schnitt & Fibonacci Binet-Formel")
    func testGoldenRatioAndFibonacci() throws {
        // 1. Goldener Schnitt Definition: Phi = (1 + sqrt(5)) / 2 approx 1.6180339887
        let phiItem = catalog.find(id: "math_golden_ratio")
        #expect(phiItem != nil)

        // 2. Goldener Schnitt Proportion: a = b * 1.6180339887
        guard let propItem = catalog.find(id: "math_golden_ratio_prop") else {
            Issue.record("math_golden_ratio_prop nicht gefunden")
            return
        }
        let outProp = try service.calculate(
            formula: propItem,
            targetVariable: "a",
            rawInputs: ["b": 10.0],
            inputUnits: ["b": "m"],
            targetUnit: "m"
        )
        #expect(abs(outProp.resultValue - 16.180339887) < 1e-4)

        // 3. Fibonacci Binet-Formel: F_10 = 55
        guard let fibItem = catalog.find(id: "math_fibonacci_binet") else {
            Issue.record("math_fibonacci_binet nicht gefunden")
            return
        }
        let outFib = try service.calculate(
            formula: fibItem,
            targetVariable: "Fn",
            rawInputs: ["n": 10.0],
            inputUnits: ["n": "1"],
            targetUnit: "1"
        )
        // 10-te Fibonacci Zahl ist genau 55
        #expect(abs(outFib.resultValue - 55.0) < 1e-3)
    }

    @Test("S-206: Automatische Versionsverwaltung (AppVersion)")
    func testAppVersion() {
        #expect(!AppVersion.version.isEmpty)
        #expect(AppVersion.displayString.hasPrefix("v"))
        #expect(!AppVersion.build.isEmpty)
        #expect(AppVersion.fullDescription.contains(AppVersion.version))
    }

    @Test("S-207: Eiformen und Wirbeltrichter im Katalog (96 Formeln)")
    func testEggAndVortexFormulas() throws {
        #expect(catalog.formulas.count == 96)
        #expect(catalog.find(id: "math_egg_volume_narushin") != nil)
        #expect(catalog.find(id: "phys_vortex_depth") != nil)
        #expect(!catalog.search(query: "Ei").isEmpty)
        #expect(!catalog.search(query: "Wirbel").isEmpty)

        // Hühnerei 57 x 44 mm: Volumen nach Narushin = 58,10 cm³
        let egg = catalog.find(id: "math_egg_volume_narushin")!
        let eggOut = try service.calculate(
            formula: egg, targetVariable: "V",
            rawInputs: ["L": 57.0, "B": 44.0],
            inputUnits: ["L": "mm", "B": "mm"], targetUnit: "cm³")
        #expect(abs(eggOut.resultValue - 58.10) < 0.05)

        // Eiform-Index = 77,19 %
        let index = catalog.find(id: "math_egg_shape_index")!
        let indexOut = try service.calculate(
            formula: index, targetVariable: "I",
            rawInputs: ["B": 44.0, "L": 57.0],
            inputUnits: ["B": "mm", "L": "mm"], targetUnit: "%")
        #expect(abs(indexOut.resultValue - 77.19) < 0.05)

        // Ei-Oberfläche als Sphäroid (asin) = 73,10 cm²
        let spheroid = catalog.find(id: "math_egg_surface_spheroid")!
        let spheroidOut = try service.calculate(
            formula: spheroid, targetVariable: "S",
            rawInputs: ["a": 28.5, "b": 22.0, "e": 0.6357],
            inputUnits: ["a": "mm", "b": "mm", "e": "1"], targetUnit: "cm²")
        #expect(abs(spheroidOut.resultValue - 73.10) < 0.1)

        // Eiprofil numerisch nach L auflösen (Variable kommt mehrfach vor)
        let profile = catalog.find(id: "math_egg_profile_huegelschaeffer")!
        let profileOut = try service.calculate(
            formula: profile, targetVariable: "L",
            rawInputs: ["y": 19.7783, "B": 44.0, "w": 3.0, "x": 10.0],
            inputUnits: ["y": "mm", "B": "mm", "w": "mm", "x": "mm"], targetUnit: "mm")
        #expect(abs(profileOut.resultValue - 57.0) < 0.1)

        // Wirbeltrichter: Tiefe bei vmax = 2 m/s ist 0,408 m
        let depth = catalog.find(id: "phys_vortex_depth")!
        let depthOut = try service.calculate(
            formula: depth, targetVariable: "H",
            rawInputs: ["vmax": 2.0, "g": 9.81],
            inputUnits: ["vmax": "m/s", "g": "m/s²"], targetUnit: "m")
        #expect(abs(depthOut.resultValue - 0.4077) < 0.001)

        // Zirkulation und Druckabfall
        let circulation = catalog.find(id: "phys_vortex_circulation")!
        let circOut = try service.calculate(
            formula: circulation, targetVariable: "Gamma",
            rawInputs: ["r": 0.05, "v": 2.0],
            inputUnits: ["r": "m", "v": "m/s"], targetUnit: "m²/s")
        #expect(abs(circOut.resultValue - 0.6283) < 0.001)

        let pressure = catalog.find(id: "phys_vortex_pressure_drop")!
        let pressureOut = try service.calculate(
            formula: pressure, targetVariable: "dp",
            rawInputs: ["rho": 1000.0, "vmax": 2.0],
            inputUnits: ["rho": "kg/m³", "vmax": "m/s"], targetUnit: "Pa")
        #expect(abs(pressureOut.resultValue - 4000.0) < 0.001)
    }
}
