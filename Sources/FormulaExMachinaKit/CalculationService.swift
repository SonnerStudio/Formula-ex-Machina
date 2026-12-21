import Foundation
import FormulaEngine

public struct CalculationOutput: Sendable, Equatable {
    public let targetVariable: String
    public let resultValue: Double
    public let resultUnit: String
    public let isolatedFormulaLaTeX: String
    public let steps: [TransformationStep]
    public let siValue: Double

    public init(
        targetVariable: String,
        resultValue: Double,
        resultUnit: String,
        isolatedFormulaLaTeX: String,
        steps: [TransformationStep],
        siValue: Double
    ) {
        self.targetVariable = targetVariable
        self.resultValue = resultValue
        self.resultUnit = resultUnit
        self.isolatedFormulaLaTeX = isolatedFormulaLaTeX
        self.steps = steps
        self.siValue = siValue
    }
}

public struct CalculationService: Sendable {
    public static let shared = CalculationService()

    private let isolator = SymbolicIsolator()
    private let evaluator = ExpressionEvaluator()
    private let converter = UnitConverter.shared

    public init() {}

    /// Führt die vollständige Berechnung einer Formel durch
    /// - Parameters:
    ///   - formula: Das Formelmodell
    ///   - targetVariable: Die freizustellende Zielvariable (z. B. "m")
    ///   - rawInputs: Eingegebene Werte der anderen Variablen (z. B. ["F": 100.0, "a": 5.0])
    ///   - inputUnits: Gewählte Einheiten der Eingaben (z. B. ["F": "N", "a": "m/s²"])
    ///   - targetUnit: Gewünschte Zieleinheit für das Ergebnis (z. B. "kg")
    public func calculate(
        formula: FormulaItem,
        targetVariable: String,
        rawInputs: [String: Double],
        inputUnits: [String: String],
        targetUnit: String
    ) throws -> CalculationOutput {
        guard let equation = formula.parsedEquation else {
            throw MathError.parseError("Formelgleichung '\(formula.rawEquation)' konnte nicht geparst werden.")
        }

        // 1. Eingaben in die Standardeinheiten der Variablen umrechnen
        var siInputs: [String: Double] = [:]
        for variable in formula.variables where variable.symbol != targetVariable {
            let symbol = variable.symbol
            guard let rawVal = rawInputs[symbol] else {
                throw MathError.undefinedVariable(symbol)
            }

            let selectedUnit = inputUnits[symbol] ?? variable.defaultUnit
            let siVal = converter.convert(value: rawVal, from: selectedUnit, to: variable.defaultUnit) ?? rawVal
            siInputs[symbol] = siVal
        }

        // 2. Symbolisch nach targetVariable umstellen und auswerten.
        //    Kommt die Variable mehrfach vor (z. B. Eiprofil nach L),
        //    wird sie wie in der Android-Version numerisch bestimmt.
        let calculatedSIValue: Double
        let steps: [TransformationStep]
        let isolatedLaTeX: String
        do {
            let isolation = try isolator.isolate(target: targetVariable, in: equation)
            calculatedSIValue = try evaluator.evaluate(isolation.isolatedExpression, with: siInputs)
            steps = isolation.steps
            isolatedLaTeX = "\(targetVariable) = \(isolation.isolatedExpression.toLaTeX)"
        } catch MathError.cannotIsolate(_) {
            calculatedSIValue = try solveNumeric(
                target: targetVariable, equation: equation, values: siInputs)
            steps = [
                TransformationStep(stepNumber: 1, explanation: "Ausgangsgleichung", equation: equation),
                TransformationStep(
                    stepNumber: 2,
                    explanation: "Die Variable kommt mehrfach vor – sie wird numerisch mit dem Bisektionsverfahren bestimmt",
                    equation: Equation(lhs: .symbol(targetVariable), rhs: .number(calculatedSIValue))
                )
            ]
            isolatedLaTeX = "\(targetVariable) \u{2248} \(calculatedSIValue) \\text{ (numerisch)}"
        }

        // 4. Umrechnung des SI-Ergebnisses in die gewünschte Zieleinheit
        let defaultTargetUnit = formula.variables.first { $0.symbol == targetVariable }?.defaultUnit ?? targetUnit
        let finalValue = converter.convert(value: calculatedSIValue, from: defaultTargetUnit, to: targetUnit) ?? calculatedSIValue

        return CalculationOutput(
            targetVariable: targetVariable,
            resultValue: finalValue,
            resultUnit: targetUnit,
            isolatedFormulaLaTeX: isolatedLaTeX,
            steps: steps,
            siValue: calculatedSIValue
        )
    }

    /// Loest lhs = rhs numerisch nach target (Bisektion mit
    /// Vorzeichenwechsel-Suche ueber dicht gestufte Startwerte).
    private func solveNumeric(target: String, equation: Equation, values: [String: Double]) throws -> Double {
        let evaluator = self.evaluator
        func f(_ x: Double) -> Double? {
            var v = values
            v[target] = x
            guard let l = try? evaluator.evaluate(equation.lhs, with: v),
                  let r = try? evaluator.evaluate(equation.rhs, with: v) else {
                return nil
            }
            let d = l - r
            return (d.isNaN || d.isInfinite) ? nil : d
        }
        func bisect(_ a0: Double, _ b0: Double, _ fa0: Double) -> Double {
            var a = a0, b = b0, fa = fa0
            for _ in 0..<200 {
                let mid = (a + b) / 2
                guard let fm = f(mid) else {
                    var moved = false
                    for frac in [0.25, 0.75, 0.125, 0.375, 0.625, 0.875] {
                        let probe = a + (b - a) * frac
                        guard let fp = f(probe) else { continue }
                        if fp == 0 { return probe }
                        if (fp > 0) == (fa > 0) { a = probe; fa = fp } else { b = probe }
                        moved = true
                        break
                    }
                    if !moved { b = mid }
                    continue
                }
                if fm == 0 || abs(b - a) < 1e-14 * max(1, abs(mid)) { return mid }
                if (fm > 0) == (fa > 0) { a = mid; fa = fm } else { b = mid }
            }
            return (a + b) / 2
        }
        // Zuerst ganzzahlige Werte (z. B. Binet-Formel), dann reelle Startwerte
        for sign in [1.0, -1.0] {
            var prevX: Double? = nil
            var prevF: Double? = nil
            for i in 0...200 {
                let x = sign * Double(i)
                guard let fx = f(x) else { continue }
                if fx == 0 { return x }
                if let px = prevX, let pf = prevF, (fx > 0) != (pf > 0) {
                    let root = bisect(px, x, pf)
                    if let fr = f(root), abs(fr) < 1e-6 * max(1, abs(pf)) { return root }
                    return px + (x - px) * abs(pf) / (abs(pf) + abs(fx))
                }
                prevX = x; prevF = fx
            }
        }
        var seeds: [Double] = [0]
        var e = -12.0
        while e <= 12.0 {
            seeds.append(pow(10.0, e))
            e += 0.125
        }
        for sign in [1.0, -1.0] {
            var prevX: Double? = nil
            var prevF: Double? = nil
            for seed in seeds {
                let x = sign * seed
                guard let fx = f(x) else { continue }
                if fx == 0 { return x }
                if let px = prevX, let pf = prevF, (fx > 0) != (pf > 0) {
                    return bisect(px, x, pf)
                }
                prevX = x; prevF = fx
            }
        }
        throw MathError.cannotIsolate(
            "Für '\(target)' wurde mit den eingegebenen Werten keine reelle Lösung gefunden. Bitte Eingaben prüfen.")
    }
}
