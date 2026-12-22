/**
 * Ajuda a levar o usuario ao checkout hospedado (dLocal Go) sem perder a aba do sistema.
 *
 * A aba do checkout e aberta DENTRO do clique, antes de chamar o back-end, porque navegadores
 * (principalmente Safari) bloqueiam janelas abertas depois de uma chamada assincrona. Quando a
 * resposta chega, a aba e direcionada ao link; se nao foi possivel abri-la, usa a aba atual.
 */

export function openCheckoutWindow(): Window | null {
  if (typeof window === "undefined") return null;
  try {
    return window.open("", "_blank");
  } catch {
    return null;
  }
}

/** So aceita links https (o link vem do back-end, mas nunca navegamos para outro esquema). */
export function isSafeCheckoutUrl(url: string): boolean {
  try {
    return new URL(url).protocol === "https:";
  } catch {
    return false;
  }
}

export function redirectToCheckout(checkoutWindow: Window | null, url: string): void {
  if (checkoutWindow && !checkoutWindow.closed) {
    checkoutWindow.location.href = url;
    return;
  }
  window.location.assign(url);
}

export function discardCheckoutWindow(checkoutWindow: Window | null): void {
  if (checkoutWindow && !checkoutWindow.closed) {
    checkoutWindow.close();
  }
}

/**
 * O plano e liberado quando o dLocal Go avisa o back-end (webhook), alguns segundos depois do
 * pagamento. Reconsulta os dados do usuario algumas vezes para a tela refletir o novo plano.
 */
export function scheduleRefreshes(refresh: () => void, delaysMs: number[] = [10000, 30000, 60000, 120000]): void {
  delaysMs.forEach((delay) => setTimeout(refresh, delay));
}
