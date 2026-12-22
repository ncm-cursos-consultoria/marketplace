import { me } from "@/service/auth/me";

const HOME_BY_USER_TYPE: Record<string, (id: string) => string> = {
  CANDIDATE: (id) => `/br/candidato/oportunidades/home/${id}`,
  ENTERPRISE: (id) => `/br/enterprise/${id}`,
  MENTOR: (id) => `/br/mentor/${id}`,
};

/**
 * Pagina inicial do usuario logado. Usada nas paginas de retorno do pagamento quando a aba nao
 * pode se fechar sozinha (checkout aberto na mesma aba).
 */
export async function resolveHomePath(): Promise<string> {
  try {
    const user = await me();
    const home = HOME_BY_USER_TYPE[user?.type];
    if (user?.id && home) return home(user.id);
  } catch {
    // sessao expirada ou erro de rede: cai no login
  }
  return "/br/auth/sign-in";
}