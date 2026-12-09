// Countdowns use the server's clock: serverOffsetMs = server time - local time at the moment a response arrived.
// That way a device whose clock is a few minutes off still shows correct remaining times.

export function serverOffsetMs(serverTimeIso: string, receivedAtMs: number): number {
  return Date.parse(serverTimeIso) - receivedAtMs
}

export function secondsUntil(targetIso: string, nowMs: number, offsetMs: number): number {
  return Math.max(0, Math.ceil((Date.parse(targetIso) - (nowMs + offsetMs)) / 1000))
}
