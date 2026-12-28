"""Measure reference pitch directly from packaged Opus. See SpeechPitch.kt."""
import shutil
import subprocess


def contour(path):
    import numpy as np
    if shutil.which("ffmpeg"):
        raw = subprocess.check_output(["ffmpeg", "-v", "error", "-xerror", "-i", str(path),
                                       "-ac", "1", "-ar", "16000", "-f", "s16le", "-"])
    else:
        raw = subprocess.check_output(["opusdec", "--quiet", "--rate", "16000", str(path), "-"])
    samples = np.frombuffer(raw, dtype="<i2").astype(float) / 32768
    if len(samples) < 640:
        return []
    x = np.lib.stride_tricks.sliding_window_view(samples, 640)[::320]
    x = x - x.mean(axis=1, keepdims=True)
    x = x[(x*x).mean(axis=1) >= 0.008**2]
    if not len(x):
        return []
    energy = np.pad((x*x).cumsum(axis=1), ((0, 0), (1, 0)))
    lags = np.arange(37, 190)
    denom = energy[:, 640-lags] + energy[:, -1:] - energy[:, lags]
    cov = np.fft.irfft(abs(np.fft.rfft(x, n=1280))**2)[:, lags]
    scores = 2 * cov / np.maximum(denom, 1e-12)
    mid = scores[:, 1:-1]
    peaks = (mid > .62) & (mid >= scores[:, :-2]) & (mid > scores[:, 2:])
    selected = 38 + peaks[peaks.any(axis=1)].argmax(axis=1)
    if not len(selected):
        return []
    logs = np.log(16000 / selected)
    return np.clip(.5 + logs - np.sort(logs)[len(logs)//2], 0, 1).round(4).tolist()
