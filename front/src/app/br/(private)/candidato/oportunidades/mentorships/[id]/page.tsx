"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useParams } from "next/navigation";
import {
  Clock, Video, CreditCard,
  AlertCircle, CheckCircle2,
  X,
  XCircle,
  Loader2
} from "lucide-react";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent } from "@/components/ui/card";
import { differenceInHours, format, isAfter, isBefore, subMinutes } from "date-fns";
import { ptBR } from "date-fns/locale";
import { getMentorshipAppointments, MentorshipAppointmentResponse, MentorshipAppointmentStatus } from "@/service/mentorship/appointment/get-appointments";
import { getModule } from "@/service/module/get-module";
import { getMentorById } from "@/service/user/mentor/get-mentor";
import { updateAppointmentStatus } from "@/service/mentorship/appointment/update-status";
import { toast } from "sonner";
import { createCheckoutSession } from "@/service/subscription/pay-mentorship";
import { enterCandidateMentorshipAppointment } from "@/service/mentorship/appointment/enter-appointment";
import { sendAppointmentExpectationsMessage } from "@/service/mentorship/appointment/send-message";
import { Textarea } from "@/components/ui/textarea";
import { useState } from "react";
import { MessageSquare, Send } from "lucide-react";
import { CountrySelector, PaymentCountry } from "@/components/payment/country-selector";

// Mapeamento visual atualizado com os novos status
// Fluxo invertido: o candidato paga assim que solicita (PENDING) e o mentor
// confirma depois que o pagamento é feito (PAID -> CONFIRMED).
const STATUS_MAP: Record<string | number, { label: string; color: string; icon: React.ReactNode }> = {
  [MentorshipAppointmentStatus.PENDING]: {
    label: "Aguardando Pagamento",
    color: "bg-amber-100 text-amber-700",
    icon: <AlertCircle className="h-4 w-4" />
  },
  [MentorshipAppointmentStatus.PAID]: {
    label: "Pago - Aguardando Confirmação do Mentor",
    color: "bg-blue-100 text-blue-700",
    icon: <Clock className="h-4 w-4" />
  },
  [MentorshipAppointmentStatus.CONFIRMED]: {
    label: "Mentoria Confirmada",
    color: "bg-emerald-100 text-emerald-700",
    icon: <CheckCircle2 className="h-4 w-4" />
  },
  [MentorshipAppointmentStatus.CANCELED_BY_CANDIDATE]: {
    label: "Cancelado por você",
    color: "bg-red-100 text-red-700",
    icon: <X className="h-4 w-4" />
  },
  [MentorshipAppointmentStatus.CANCELED_BY_MENTOR]: {
    label: "Cancelado pelo Mentor",
    color: "bg-gray-100 text-gray-600",
    icon: <X className="h-4 w-4" />
  },
  [MentorshipAppointmentStatus.COMPLETED]: {
    label: "Concluída",
    color: "bg-slate-100 text-slate-700",
    icon: <CheckCircle2 className="h-4 w-4" />
  }
};

function MentorshipCard({ appt }: { appt: MentorshipAppointmentResponse }) {
  const queryClient = useQueryClient();
  const [cancelReason, setCancelReason] = useState("");
  const [isCancelModalOpen, setIsCancelModalOpen] = useState(false);
  const [expectationsMessage, setExpectationsMessage] = useState("");

  const { mutate: sendMessage, isPending: isSendingMessage } = useMutation({
    mutationFn: () => sendAppointmentExpectationsMessage(appt.id, expectationsMessage),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["candidate-mentorships"] });
      toast.success("Mensagem enviada ao mentor!");
    },
    onError: () => toast.error("Não foi possível enviar a mensagem."),
  });

  const { data: module, isLoading } = useQuery({
    queryKey: ["module-details", appt.moduleId],
    queryFn: () => getModule(appt.moduleId),
    enabled: !!appt.moduleId,
  });

  const { data: mentor, isLoading: isLoadingMentor } = useQuery({
    queryKey: ["mentor-details", appt.mentorId], // Chave única para o mentor
    queryFn: () => getMentorById(appt.mentorId), // Função de serviço correta
    enabled: !!appt.mentorId,
  });

  const { mutate: cancelMentorship, isPending: isCanceling } = useMutation({
    mutationFn: () => updateAppointmentStatus(appt.id, MentorshipAppointmentStatus.CANCELED_BY_CANDIDATE, cancelReason),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["candidate-mentorships"] });
      toast.success("Cancelado com sucesso!");
      setIsCancelModalOpen(false);
    }
  });

  const [paymentCountry, setPaymentCountry] = useState<PaymentCountry>("BR");

  const { mutate: handlePayment, isPending: isPaying } = useMutation({
    mutationFn: () => createCheckoutSession(appt.id, paymentCountry),
    onSuccess: (data) => {
      if (data.checkoutUrl) {
        // Abre o checkout do gateway (Asaas ou dLocal Go) em uma nova aba;
        // se o navegador bloquear a janela, segue na aba atual.
        const checkoutWindow = window.open(data.checkoutUrl, '_blank');
        if (!checkoutWindow) {
          window.location.assign(data.checkoutUrl);
        }
      } else {
        // Mentoria gratuita: já foi confirmada direto no backend, sem gateway de pagamento.
        toast.success("Mentoria gratuita confirmada! Aguarde a confirmação do mentor.");
        queryClient.invalidateQueries({ queryKey: ["candidate-mentorships"] });
      }
    }
  });

  const status = STATUS_MAP[appt.status as keyof typeof STATUS_MAP] || STATUS_MAP.PENDING;

  const now = new Date();
  const startTime = new Date(appt.startTime);
  const endTime = new Date(appt.endTime);
  const tenMinutesBefore = subMinutes(startTime, 10);
  const isLinkAvailable = isAfter(now, tenMinutesBefore) && isBefore(now, endTime);
  const hoursUntilMeeting = differenceInHours(startTime, now);
  // PENDING: ainda não pagou, pode cancelar livremente.
  // PAID/CONFIRMED: já pagou, só pode cancelar com 24h+ de antecedência.
  const canCancel = appt.status === MentorshipAppointmentStatus.PENDING ||
    ((appt.status === MentorshipAppointmentStatus.PAID || appt.status === MentorshipAppointmentStatus.CONFIRMED) &&
      hoursUntilMeeting >= 24);

  return (
    <Card className="group relative overflow-hidden border-slate-200 rounded-3xl transition-all hover:shadow-xl hover:border-blue-100 bg-white">
      <CardContent className="p-0">
        <div className="flex flex-col md:flex-row items-stretch md:items-center">

          {/* Lado Esquerdo: Data */}
          <div className="bg-slate-50 md:w-40 flex flex-row md:flex-col items-center justify-center p-6 gap-2 border-b md:border-b-0 md:border-r border-slate-100">
            <span className="text-3xl font-black text-blue-900">
              {format(new Date(appt.startTime), "dd")}
            </span>
            <div className="flex flex-col items-center">
              <span className="text-xs font-bold uppercase tracking-widest text-slate-400">
                {format(new Date(appt.startTime), "MMM", { locale: ptBR })}
              </span>
              <span className="text-sm font-medium text-slate-600">
                {format(new Date(appt.startTime), "HH:mm")}
              </span>
            </div>
          </div>

          {/* Conteúdo: Detalhes do Módulo e Mentor */}
          <div className="flex-1 p-6 space-y-2">
            <div className="flex items-center gap-2">
              <Badge variant="outline" className={`${status.color} px-2.5 py-0.5 rounded-full flex items-center gap-1.5 font-bold text-[10px] uppercase tracking-wider`}>
                {status.icon}
                {status.label}
              </Badge>
            </div>

            {isLoading || isLoadingMentor ? (
              <div className="space-y-2">
                <div className="h-6 w-48 bg-slate-100 animate-pulse rounded" />
                <div className="h-4 w-32 bg-slate-50 animate-pulse rounded" />
              </div>
            ) : (
              <>
                <h3 className="text-xl font-bold text-slate-900">
                  {module?.title || "Mentoria Técnica"}
                </h3>
                <p className="text-sm text-slate-500 font-medium">
                  Mentor: <span className="text-blue-900">
                    {/* Corrigido: Interpolação de nome com template string */}
                    {mentor ? `${mentor.firstName} ${mentor.lastName}` : "Carregando..."}
                  </span>
                </p>
              </>
            )}
          </div>

          {/* Ações Dinâmicas */}
          <div className="p-6 md:pr-8 flex flex-col justify-center items-start md:items-end gap-3">

            {/* Botão de Pagamento: agora liberado assim que a mentoria é solicitada (PENDING) */}
            {appt.status === MentorshipAppointmentStatus.PENDING && (
              <div className="flex flex-col gap-2 w-full md:w-72">
              <CountrySelector value={paymentCountry} onChange={setPaymentCountry} disabled={isPaying} compact />
              <Button
                onClick={() => handlePayment()}
                disabled={isPaying}
                className="bg-blue-900 hover:bg-blue-800 text-white rounded-2xl gap-2 font-bold px-8 h-12 shadow-lg shadow-blue-900/20"
              >
                {isPaying ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <>
                    <CreditCard className="h-4 w-4" /> Efetuar Pagamento
                  </>
                )}
              </Button>
              </div>
            )}

            {/* Pago, mas ainda aguardando o mentor confirmar */}
            {appt.status === MentorshipAppointmentStatus.PAID && (
              <span className="text-xs text-blue-700 font-medium italic">
                Aguardando confirmação do mentor...
              </span>
            )}

            {/* Confirmado pelo mentor: sala liberada */}
            {appt.status === MentorshipAppointmentStatus.CONFIRMED && (
              <div className="flex flex-col items-center md:items-end gap-1">
                <Button
                  variant="outline"
                  className="rounded-2xl gap-2 font-bold h-12 border-emerald-200 text-emerald-700 bg-emerald-50 hover:bg-emerald-100 disabled:opacity-50"
                  onClick={() => appt.meetingUrl && window.open(appt.meetingUrl, '_blank') && enterCandidateMentorshipAppointment(appt.id)}
                  // O botão fica desabilitado se não houver URL OU se ainda não estiver no horário
                  disabled={!appt.meetingUrl || !isLinkAvailable}
                >
                  <Video className="h-4 w-4" />
                  {!isLinkAvailable
                    ? "Link disponível em breve"
                    : appt.meetingUrl
                      ? "Entrar na Sala"
                      : "Gerando link..."
                  }
                </Button>

                {/* Feedback visual opcional para o aluno saber quando libera */}
                {!isLinkAvailable && (
                  <span className="text-[10px] text-slate-400 font-medium">
                    Disponível 10 min antes do horário marcado
                  </span>
                )}
              </div>
            )}

            {/* Botão de Cancelamento Coeso */}
            {/* Botão de Cancelamento condicional */}
            {(appt.status === MentorshipAppointmentStatus.PENDING ||
              appt.status === MentorshipAppointmentStatus.PAID ||
              appt.status === MentorshipAppointmentStatus.CONFIRMED) && (
              <AlertDialog open={isCancelModalOpen} onOpenChange={setIsCancelModalOpen}>
                <AlertDialogTrigger asChild>
                  <Button
                    variant="outline"
                    disabled={!canCancel}
                    className={`w-full md:w-auto rounded-2xl gap-2 font-bold h-12 border-red-100 transition-all ${!canCancel ? "opacity-50 grayscale cursor-not-allowed" : "text-red-500 hover:bg-red-50"
                      }`}
                  >
                    <XCircle className="h-4 w-4" />
                    {hoursUntilMeeting < 24 ? "Cancelamento bloqueado" : "Cancelar Mentoria"}
                  </Button>
                </AlertDialogTrigger>

                <AlertDialogContent className="rounded-3xl border-none p-8">
                  <AlertDialogHeader>
                    <AlertDialogTitle className="text-xl font-bold text-slate-900">
                      Por que você deseja cancelar?
                    </AlertDialogTitle>
                    <AlertDialogDescription className="text-slate-500">
                      Seu cancelamento será enviado ao mentor. Lembre-se que faltam {hoursUntilMeeting}h para o encontro.
                    </AlertDialogDescription>
                  </AlertDialogHeader>

                  <div className="py-4">
                    <Textarea
                      placeholder="Descreva brevemente o motivo..."
                      className="rounded-2xl border-slate-200 focus:ring-red-500 min-h-[100px]"
                      value={cancelReason}
                      onChange={(e) => setCancelReason(e.target.value)}
                    />
                    {hoursUntilMeeting < 48 && hoursUntilMeeting >= 24 && (
                      <p className="text-[11px] text-amber-600 mt-2 font-medium flex items-center gap-1">
                        <AlertCircle className="h-3 w-3" /> Atenção: Você está cancelando com menos de 48h de antecedência.
                      </p>
                    )}
                  </div>

                  <AlertDialogFooter className="gap-3">
                    <AlertDialogCancel className="rounded-2xl h-12 font-bold border-slate-200 text-slate-500">
                      Voltar
                    </AlertDialogCancel>
                    <AlertDialogAction
                      onClick={(e) => {
                        e.preventDefault(); // Evita fechar antes da mutation terminar
                        if (cancelReason.trim().length < 5) {
                          toast.error("Por favor, descreva o motivo (mínimo 5 caracteres)");
                          return;
                        }
                        cancelMentorship();
                      }}
                      disabled={isCanceling || cancelReason.trim().length < 5}
                      className="bg-red-600 hover:bg-red-700 text-white rounded-2xl h-12 font-bold px-8"
                    >
                      {isCanceling ? <Loader2 className="h-4 w-4 animate-spin" /> : "Confirmar Cancelamento"}
                    </AlertDialogAction>
                  </AlertDialogFooter>
                </AlertDialogContent>
              </AlertDialog>
            )}

            {/* Tooltip de aviso se não puder cancelar */}
            {appt.status !== MentorshipAppointmentStatus.PENDING && hoursUntilMeeting < 24 && (
              <span className="text-[10px] text-red-400 font-medium italic">
                Cancelamento disponível apenas até 24h antes do início.
              </span>
            )}

            {/* Recado para o mentor: liberado após o pagamento, envio único */}
            {(appt.status === MentorshipAppointmentStatus.PAID ||
              appt.status === MentorshipAppointmentStatus.CONFIRMED) && (
              <div className="w-full md:w-80 mt-2">
                {appt.candidateExpectationsMessage ? (
                  <div className="bg-slate-50 border border-slate-100 rounded-2xl p-3 text-xs text-slate-500">
                    <p className="font-bold text-slate-600 flex items-center gap-1 mb-1">
                      <MessageSquare className="h-3 w-3" /> Mensagem enviada ao mentor
                    </p>
                    <p className="italic">"{appt.candidateExpectationsMessage}"</p>
                  </div>
                ) : (
                  <div className="space-y-2">
                    <Textarea
                      placeholder="Conte ao mentor o que deseja da mentoria, dúvidas e expectativas para alinharem juntos..."
                      className="rounded-2xl border-slate-200 text-xs min-h-[70px]"
                      value={expectationsMessage}
                      onChange={(e) => setExpectationsMessage(e.target.value)}
                    />
                    <Button
                      size="sm"
                      onClick={() => sendMessage()}
                      disabled={isSendingMessage || expectationsMessage.trim().length === 0}
                      className="w-full rounded-xl gap-2 font-bold bg-slate-900 hover:bg-slate-800 text-white"
                    >
                      {isSendingMessage ? <Loader2 className="h-4 w-4 animate-spin" /> : <><Send className="h-3 w-3" /> Enviar mensagem ao mentor</>}
                    </Button>
                  </div>
                )}
              </div>
            )}
          </div>
        </div>
      </CardContent>
    </Card>
  );
}

export default function CandidateMentorshipsPage() {
  const { id: candidateId } = useParams();

  const { data: appointments, isLoading } = useQuery({
    queryKey: ["candidate-mentorships"],
    queryFn: () => getMentorshipAppointments({ candidateIds: [candidateId as string] }),
    enabled: !!candidateId,
  });

  return (
    <div className="p-6 md:p-10 max-w-6xl mx-auto space-y-8 animate-in fade-in duration-500">
      <header className="flex flex-col gap-2">
        <h1 className="text-3xl font-extrabold text-slate-900 tracking-tight flex items-center gap-3">
          <Clock className="h-8 w-8 text-blue-900" /> Minhas Mentorias
        </h1>
        <p className="text-slate-500">
          Gerencie seus agendamentos. Verifique o status e acesse o link das reuniões confirmadas.
        </p>
      </header>

      <div className="grid gap-6">
        {isLoading ? (
          <div className="flex justify-center py-20">
            <div className="h-8 w-8 border-4 border-blue-900/20 border-t-blue-900 rounded-full animate-spin" />
          </div>
        ) : appointments?.length === 0 ? (
          <div className="text-center py-24 bg-slate-50 rounded-3xl border-2 border-dashed border-slate-200 text-slate-400">
            Nenhuma mentoria agendada até o momento.
          </div>
        ) : (
          appointments?.map((appt) => (
            <MentorshipCard key={appt.id} appt={appt} />
          ))
        )}
      </div>
    </div>
  );
}