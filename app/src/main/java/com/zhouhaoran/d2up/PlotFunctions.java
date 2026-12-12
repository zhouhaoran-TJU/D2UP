package com.zhouhaoran.d2up;

/** plot block 支持的内置函数。未定义处返回 NaN，绘制时断开曲线。 */
public final class PlotFunctions {
    private PlotFunctions() {
    }

    public static double eval(String fn, double x) {
        switch (fn) {
            case "relu":
                return Math.max(0, x);
            case "leaky_relu":
                return x > 0 ? x : 0.1 * x;
            case "sigmoid":
                return sigmoid(x);
            case "tanh":
                return Math.tanh(x);
            case "gelu":
                return 0.5 * x * (1 + Math.tanh(Math.sqrt(2 / Math.PI) * (x + 0.044715 * x * x * x)));
            case "silu":
                return x * sigmoid(x);
            case "softplus":
                return Math.log1p(Math.exp(x));
            case "step":
                return x > 0 ? 1 : 0;
            case "exp":
                return Math.exp(x);
            case "log":
                return x > 0 ? Math.log(x) : Double.NaN;
            case "square":
            case "mse_loss":
                return x * x;
            case "abs":
                return Math.abs(x);
            case "sin":
                return Math.sin(x);
            case "cos":
                return Math.cos(x);
            case "gaussian":
                return Math.exp(-x * x / 2) / Math.sqrt(2 * Math.PI);
            case "linear":
                return x;
            case "cosine_lr":
                return 0.5 * (1 + Math.cos(Math.PI * clamp01(x)));
            case "warmup_cosine": {
                double t = clamp01(x);
                double warm = 0.1;
                return t < warm ? t / warm : 0.5 * (1 + Math.cos(Math.PI * (t - warm) / (1 - warm)));
            }
            case "linear_decay":
                return 1 - clamp01(x);
            case "alpha_bar_linear": {
                // β 从 1e-4 线性增到 0.02，T=1000：ᾱ(t)=exp(-Σβ)
                double t = clamp01(x) * 1000;
                double b0 = 1e-4;
                double b1 = 0.02;
                return Math.exp(-(b0 * t + (b1 - b0) * t * t / 2000));
            }
            case "alpha_bar_cosine": {
                double s = 0.008;
                double t = clamp01(x);
                double f = Math.cos((t + s) / (1 + s) * Math.PI / 2);
                double f0 = Math.cos(s / (1 + s) * Math.PI / 2);
                return (f * f) / (f0 * f0);
            }
            case "kl_curve":
                return x > 0 ? x * Math.log(x) : (x == 0 ? 0 : Double.NaN);
            case "huber":
                return Math.abs(x) <= 1 ? 0.5 * x * x : Math.abs(x) - 0.5;
            case "ce_loss":
                return x > 0 ? -Math.log(x) : Double.NaN;
            case "focal_loss":
                return x > 0 ? -(1 - x) * (1 - x) * Math.log(x) : Double.NaN;
            default:
                return Double.NaN;
        }
    }

    private static double sigmoid(double x) {
        return 1 / (1 + Math.exp(-x));
    }

    private static double clamp01(double x) {
        return Math.max(0, Math.min(1, x));
    }
}
