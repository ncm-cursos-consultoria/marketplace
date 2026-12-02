package com.ncm.marketplace.usecases.services.email;

import com.ncm.marketplace.usecases.services.query.user.UserEnterpriseQueryService;
import com.ncm.marketplace.domains.user.UserEnterprise;

import com.ncm.marketplace.domains.user.candidate.UserCandidate;
import com.ncm.marketplace.usecases.services.query.user.candidate.UserCandidateQueryService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;
    private final UserCandidateQueryService userCandidateQueryService;
    private final UserEnterpriseQueryService userEnterpriseQueryService;

    @Value("${myapp.mail.from}")
    private String fromEmail;

    public String sendHelloWorldEmail(String toEmail) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, "utf-8");

            helper.setFrom(new InternetAddress(fromEmail, "NCM Marketplace (No-Reply)"));

            helper.setTo(toEmail);

            helper.setSubject("Olá Mundo do Marketplace! (Via SendGrid)");

            String htmlBody = "<h1>Olá, Mundo!</h1>" +
                    "<p>Este é um e-mail de teste enviado pelo <strong>Spring Boot</strong> usando SendGrid.</p>";
            helper.setText(htmlBody, true);

            mailSender.send(mimeMessage);

            return "Email enviado com sucesso!";

        } catch (Exception e) {
            log.info("Falha ao enviar email: " + e.getMessage());
            throw new RuntimeException("Erro ao enviar e-mail: " + e.getMessage());
        }
    }

    public void sendForgotPasswordEmail(String toEmail, String fourDigitCode) {
        try {
            final String RECOVERY_URL = "https://marketplace.ncmconsultoria.com.br/br/auth/recover-password";

            String htmlBody = loadTemplate("forgotPasswordTemplate.html");

            htmlBody = htmlBody.replace("#CODIGO#", fourDigitCode);
            htmlBody = htmlBody.replace("#URL_RECUPERACAO#", RECOVERY_URL);
            htmlBody = htmlBody.replace("#EMAIL#", toEmail);

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, "utf-8");

            helper.setFrom(new InternetAddress(fromEmail, "NCM Marketplace (No-Reply)"));
            helper.setTo(toEmail);
            helper.setSubject("Seu código de recuperação de senha");
            helper.setText(htmlBody, true);

            mailSender.send(mimeMessage);

        } catch (Exception e) {
            log.info("Falha ao enviar email: " + e.getMessage());
            throw new RuntimeException("Erro ao enviar e-mail de recuperação: " + e.getMessage());
        }
    }

    private String loadTemplate(String templateName) throws IOException {
        ClassPathResource resource = new ClassPathResource("templates/" + templateName);

        try (InputStream inputStream = resource.getInputStream()) {
            byte[] bytes = inputStream.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    public void sendCandidateAppointmentRequested(String email, String moduloName, String data, String hora) throws IOException {
        String subject = "Solicitação de Mentoria Enviada - NCM Marketplace";
        String template = loadTemplate("candidateAppointmentSolicited.html"); // Carrega o HTML definido anteriormente

        String content = template
                .replace("#NOME_MODULO#", moduloName)
                .replace("#DATA#", data)
                .replace("#HORA#", hora);

        sendEmail(email, subject, content);
    }

    public void sendCandidateAppointmentApproved(String email, String moduloName, String valor) throws IOException {
        String subject = "Sua mentoria foi aprovada! Efetue o pagamento";
        String template = loadTemplate("candidateAppointmentConfirmedByMentor.html");

        String content = template
                .replace("#NOME_MODULO#", moduloName)
                .replace("#VALOR#", valor);

        sendEmail(email, subject, content);
    }

    public void sendCandidatePaymentConfirmed(String email, String moduloName) throws IOException {
        String subject = "Pagamento Confirmado - Tudo pronto para sua Mentoria!";
        String template = loadTemplate("candidateAppointmentPaid.html");

        String content = template
                .replace("#NOME_MODULO#", moduloName);

        sendEmail(email, subject, content);
    }

    public void sendCandidateAppointmentCanceled(String email, String moduloName) throws IOException {
        String subject = "Agendamento de Mentoria Cancelado";
        String template = loadTemplate("candidateAppointmentCanceled.html");

        String content = template.replace("#NOME_MODULO#", moduloName);

        sendEmail(email, subject, content);
    }

    public void sendMentorNewRequest(String email, String mentorName, String candidateName, String moduloName, String data, String hora) throws IOException {
        String subject = "Nova Solicitação de Mentoria Recebida";
        String template = loadTemplate("mentorAppointmentSolicited.html");

        String content = template
                .replace("#NOME_MENTOR#", mentorName)
                .replace("#NOME_ALUNO#", candidateName)
                .replace("#NOME_MODULO#", moduloName)
                .replace("#DATA#", data)
                .replace("#HORA#", hora);

        sendEmail(email, subject, content);
    }

    public void sendMentorPaymentConfirmed(String email, String mentorName, String candidateName) throws IOException {
        String subject = "Mentoria Confirmada e Paga!";
        String template = loadTemplate("mentorAppointmentPaid.html");

        String content = template
                .replace("#NOME_MENTOR#", mentorName)
                .replace("#NOME_ALUNO#", candidateName);

        sendEmail(email, subject, content);
    }

    public void sendMentorCanceledByStudent(String email, String mentorName, String candidateName, String moduloName, String data, String hora) throws IOException {
        String subject = "Um agendamento foi cancelado";
        String template = loadTemplate("mentorAppointmentCancelled.html");

        String content = template
                .replace("#NOME_MENTOR#", mentorName)
                .replace("#NOME_ALUNO#", candidateName)
                .replace("#NOME_MODULO#", moduloName)
                .replace("#DATA#", data)
                .replace("#HORA#", hora);

        sendEmail(email, subject, content);
    }

    public void sendCandidateExpectationsMessageToMentor(String email, String mentorName, String candidateName, String moduloName, String message) throws IOException {
        String subject = "Mensagem de " + candidateName + " sobre a mentoria de " + moduloName;

        String content = "<div style=\"font-family: Arial, sans-serif; color: #333; line-height: 1.6;\">"
                + "<p>Olá, " + mentorName + "!</p>"
                + "<p>O candidato <strong>" + candidateName + "</strong> confirmou o pagamento da mentoria do módulo "
                + "<strong>" + moduloName + "</strong> e enviou a seguinte mensagem para alinhar expectativas e o plano do encontro:</p>"
                + "<blockquote style=\"background:#f9f9f9;border-left:4px solid #1e3a8a;padding:12px 16px;margin:16px 0;\">"
                + message.replace("\n", "<br/>")
                + "</blockquote>"
                + "<p>Acesse sua agenda na plataforma para confirmar o agendamento e ver mais detalhes.</p>"
                + "</div>";

        sendEmail(email, subject, content);
    }

    public void sendMentorReminder(String email, String mentorName, String candidateName, String moduloName) throws IOException {
        String subject = "Lembrete: Sua mentoria começa em 1 hora";
        String template = loadTemplate("mentorAppointmentRemember.html");

        String content = template
                .replace("#NOME_MENTOR#", mentorName)
                .replace("#NOME_ALUNO#", candidateName)
                .replace("#NOME_MODULO#", moduloName);

        sendEmail(email, subject, content);
    }

    private void sendEmail(String to, String subject, String content) throws UnsupportedEncodingException {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());

            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(content, true);
            helper.setFrom(new InternetAddress(fromEmail, "NCM Marketplace (No-Reply)"));

            mailSender.send(message);
        } catch (MessagingException e) {
            log.error("Erro técnico ao enviar e-mail para {}: {}", to, e.getMessage());
            throw new RuntimeException("Falha ao enviar e-mail", e);
        }
    }

    public void sendFinishProfileEmail(String email, String candidateName) throws IOException {
        String subject = "Termine seu perfil!";
        String template = loadTemplate("finishProfile.html");

        String content = template
                .replace("#NOME_ALUNO#", candidateName)
                .replace("#EMAIL_CANDIDATO#", email);

        sendEmail(email, subject, content);

        log.info("Finish profile email sent to user email {}", email);
    }

    public void sendInviteEmail(String email, String firstName, String randomPassword) throws IOException {
        String subject = "Convite para a plataforma NCM Marketplace!";
        String template = loadTemplate("inviteMentor.html");

        String content = template
                .replace("#NOME_MENTOR#", firstName)
                .replace("#EMAIL_MENTOR#", email)
                .replace("#RANDOM_PASSWORD#", randomPassword);

        sendEmail(email, subject, content);

        log.info("Invite email sent to mentor email {}", email);
    }

   public String sendMarketingEmail(String subject, String templateName) throws IOException {
        List<UserCandidate> candidates = userCandidateQueryService.findAllByReceiveEmail(Boolean.TRUE);
        candidates.sort(Comparator.comparing(UserCandidate::getCreatedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        int counter = 0;
        int limit = 200;
        String template = loadTemplate(templateName);
        Set<String> sentEmails = new HashSet<>();
        for (UserCandidate userCandidate : candidates) {
            if (counter >= limit) break;
            String email = userCandidate.getEmail();
            if (email == null || email.isBlank()) continue;
            String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
            if (!sentEmails.add(normalizedEmail)) continue;
            sendEmail(email.trim(), subject, template);
            counter++;
        }
        return "Marketing emails sent to newest 200 candidates on the platform";
    }

   // Limite diário total: 170 e-mails (150 candidatos + 20 empresas)
   private static final int MARKETING_CANDIDATES_LIMIT = 10;
   private static final int MARKETING_ENTERPRISES_LIMIT = 10;

   public void sendMarketingEmailToAll(String subject, String templateName) throws IOException {
    int candidatesSent = 0;
    int enterprisesSent = 0;
    Set<String> sentEmails = new HashSet<>();

    // Envia para os 150 candidatos cadastrados mais recentemente (que aceitam receber e-mail)
    String candidateTemplate = loadTemplate("marketingCandidateMentorships.html");

    List<UserCandidate> candidates = userCandidateQueryService
            .findNewestByReceiveEmail(Boolean.TRUE, MARKETING_CANDIDATES_LIMIT);
    for (UserCandidate candidate : candidates) {
        String email = candidate.getEmail();
        if (email == null || email.isBlank() || !sentEmails.add(email.trim().toLowerCase(Locale.ROOT))) {
            continue;
        }
        try {
            sendEmail(email.trim(), subject, candidateTemplate);
            candidatesSent++;
            log.info("Marketing email enviado para candidato: {}", email.trim());
        } catch (Exception e) {
            log.error("Erro ao enviar para candidato {}: {}", email.trim(), e.getMessage());
        }
    }

    // Envia para as 20 empresas cadastradas mais recentemente (que aceitam receber e-mail)
    String enterpriseTemplate = loadTemplate("marketingPlatformEmail.html");

    List<UserEnterprise> enterprises = userEnterpriseQueryService
            .findNewestByReceiveEmail(Boolean.TRUE, MARKETING_ENTERPRISES_LIMIT);
    for (UserEnterprise enterprise : enterprises) {
        String email = enterprise.getEmail();
        if (email == null || email.isBlank() || !sentEmails.add(email.trim().toLowerCase(Locale.ROOT))) {
            continue;
        }
        try {
            sendEmail(email.trim(), subject, enterpriseTemplate);
            enterprisesSent++;
            log.info("Marketing email enviado para empresa: {}", email.trim());
        } catch (Exception e) {
            log.error("Erro ao enviar para empresa {}: {}", email.trim(), e.getMessage());
        }
    }

    log.info("Marketing emails enviados: {} candidatos e {} empresas (total {})",
            candidatesSent, enterprisesSent, candidatesSent + enterprisesSent);
   }

   public void sendMarketingEmailToLeads(String subject, String templateName) throws IOException {
    String template = loadTemplate("marketingPlatformEmail.html");
    
    List<String> leadEmails = List.of(
        "joel@sygmatec.com.br",
        "abertura@terceirizacaocontabil.com.br",
        "chagas_filhos@ig.com.br"
    );

    for (String email : leadEmails) {
        try {
            sendEmail(email, subject, template);
            log.info("Marketing email enviado para lead: {}", email);
        } catch (Exception e) {
            log.error("Erro ao enviar para lead {}: {}", email, e.getMessage());
        }
    }
   }

   // -----------------------------------------------------------------
    // Candidatos Lead (externos, nao cadastrados na plataforma)
    // Lista completa dividida em lotes de 300.
    // O lote enviado e determinado pelo numero do dia no ano:
    //   lote = (dayOfYear / 12) % totalLotes
    // Assim a cada ~12 dias um lote diferente e enviado automaticamente.
    // -----------------------------------------------------------------
    public static final List<String> CANDIDATE_LEAD_EMAILS = List.of(
        // VVV COLE AQUI OS +800 E-MAILS DOS CANDIDATOS LEAD VVV
    "24_JUNIO_SA@RCONSULTORES.COM.PY",
    "7demayo@click.com.py",
    "abanico.sa12@gmail.com",
    "ADALBERTODEL@HOTMAIL.COM",
    "info@adn.com.py",
    "digitalcut42@gmail.com",
    "abelectro18@gmail.com",
    "akihiroishibashi@exactaconsultora.com.py",
    "aldo.godoy@mecalmuebles.com.py",
    "inforspeed@gmail.com",
    "alexquesnel.ard@gmail.com",
    "alk_paraguay@hotmail.com",
    "alternativa2293@hotmail.com",
    "gerencia@vinadercomputacion.com",
    "paola@ghm.com.py",
    "lbernal@unparsa.com",
    "compunew.pc@gmail.com",
    "jorge.saavedra@arauco.com.py",
    "arealimitesa@hotmail.com",
    "orlifarina@hotmail.com",
    "arnaljob79@gmail.com",
    "janderson.canton@hotmail.com",
    "uoc_arva@hotmail.com",
    "alejandro.piera@ghp.com.py",
    "asgapa.py@gmail.com",
    "info@bdasociados.com.py",
    "bellmountsa@gmail.com",
    "contacto@esfera.com.y",
    "rodrigo@bit.com.py",
    "crconsultora.py@gmail.com",
    "licitaciones@blackcolors.com.py",
    "blancagissellf@gmail.com",
    "blas.arevalos@gmail.com",
    "miguel.gonzalez@blueocean.com.py",
    "administracion@borealis.com.py",
    "boszsrl@hotmail.com",
    "carloscaballero_2005@hotmail.com",
    "construtech.ea@gmail.com",
    "info@capitolio.com.py",
    "aracarlos561@gmail.com",
    "EMSCONSULTING123@GMAIL.COM",
    "carol.lopezarate@hotmail.com",
    "crvd75@hotmail.com",
    "celsoamarilla@hotmail.com",
    "contacto@cds.com.py",
    "clauramos379@gmail.com",
    "empresa@codium.com.py",
    "americo@compredeusa.com.py",
    "avierci@compucompras.com.py",
    "administracion@cplus.com.py",
    "arturo.tauber@consist.com.py",
    "INFO@HORUSTEK.COM",
    "adrianav@ryf.com.py",
    "hlarroza@promec.com.py",
    "consorcio-teisa-epesa@teisa.com.py",
    "rossy_rios09@hotmail.com",
    "info@bytepy.com",
    "jfgs@consultronic.com",
    "licitaciones@edisol.com.py",
    "cscomercial@hotmail.es",
    "dangelo@mti.com.py",
    "daniel.veraf@gmail.com",
    "dariosainger@hotmail.com",
    "info@diacero.com.py",
    "diegojarolin@hotmail.com",
    "hernan_copeg@hotmail.com",
    "gerencia@distribuidoraelsol.com.py",
    "comercial@domopy.com",
    "wenger.christian@gmail.com",
    "edrcoronel2023@gmail.com",
    "edicionesyarte@par.net.py",
    "edydsi@outlook.com",
    "crt@crt.com.py",
    "alegim89@hotmail.com",
    "emisa@emisa.com.py",
    "EMS_GROUP@HOTMAIL.COM",
    "jossymedina@yahoo.com",
    "k-r-en20@hotmail.com",
    "paola@eos.com.py",
    "alan@equipro.com.py",
    "escolta_srl@hotmail.com",
    "carlos78solrac@hotmail.com",
    "ventas@robotica.com.py",
    "fabian0902@hotmail.com",
    "falcovelloso@yahoo.com",
    "info@gruposeg.com.py",
    "fergonzalezlucas87@gmail.com",
    "fransu03@gmail.com",
    "franciscosabinorotela@gmail.com",
    "freddyazuaga@gmail.com",
    "fredy7v7@gmail.com",
    "licitaciones@freelancer.com.py",
    "frigonsa@gmail.com",
    "fullobraseas@gmail.com",
    "genaro78pineda@gmail.com",
    "licitaciones@brig.com.py",
    "gerardodasilvas@gmail.com",
    "gildostd@hotmail.com",
    "gmarketsrl@hotmail.com",
    "luzmariaarce@gmail.com",
    "gm.ing.con.srl@gmail.com",
    "TTLELECTRONICA@GMAIL.COM",
    "diegogrupomegga@gmail.com",
    "gruponsparaguay@gmail.com",
    "licitaciones@gsmnitro.com",
    "gbgoil@gmail.com",
    "ecoplotter2@gmail.com",
    "licitaciones@glventas.com",
    "microtek.informatica.adm@gmail.com",
    "hybtradingsa.2005@gmail.com",
    "hscb1962@hotmail.com",
    "handrug@hotmail.com",
    "hgaleano76@hotmail.com",
    "impresoraspvc01@hotmail.es",
    "info@grupohlc.com.py",
    "administracion@elefantemental.com",
    "paulgiralt@gmail.com",
    "imperiogroupsa@hotmail.com",
    "sanlorenzosa03@gmail.com",
    "info@sanramon.com.py",
    "recepcion@froesehorsch.om",
    "INNOVACIONESTEC.SA@GMAIL.COM",
    "licitaciones@pleriondata.com",
    "ventas@inovasi.com.py",
    "javier_pujol@interop-la.com",
    "diego@inteseg.com.py",
    "info@ioconsrl.com",
    "gbacteke@hotmail.com",
    "vigonzа74@hotmail.com",
    "admin@solucionesempresariales.com.py",
    "jiramsociedadanonima@gmail.com",
    "jbritoscsi@gmail.com",
    "johannatroche@hotmail.com",
    "mg.consultora.enc@gmail.com",
    "paravosgrafica@gmail.com",
    "distrisyj@hotmail.com",
    "jorge.aj1@hotmail.com",
    "flechadeoro@gmail.com",
    "licitaciones@setcom.com.py",
    "jose.velazquez@agenciaintegral.com.py",
    "jmesys@hotmail.com",
    "ventas@raden.com.py",
    "arnohayquejasoloalegria@hotmail.com",
    "jnunez@quickinformatica.com.py",
    "jmgcerna@gmail.com",
    "contacto@nissi.com.py",
    "cesar.mendez@hotmail.es",
    "justintimedistribuidora@gmail.com",
    "noenoe290688@hotmail.com",
    "lasperlas.emprend.sa@hotmail.com",
    "documentaciones.lesa@gmail.com",
    "orlifarina@hotmail.com",
    "leonir@kdm.com.py",
    "zonanortecomercial2012@gmail.com",
    "liduvinarojas@hotmail.com",
    "ebeninformatica@gmail.com",
    "lorenagomez@logosrl.com.py",
    "patria.py1811@gmail.com",
    "cellcompnaranjal@gmail.com",
    "lgtrading_79@hotmail.com",
    "lourdes.durelli@acquaconsult.com",
    "licitaciones@lugal.com.py",
    "presupuestoimpresion01@gmail.com",
    "luismena925@gmail.com",
    "contablidad@manpizzo.com.py",
    "templarioservis@gmail.com",
    "mmn.ing@hotmail.com",
    "mar_duar85@hotmail.com",
    "info@mcsnegocios.com",
    "dorisromero012@hotmail.com",
    "marioandresaguilera@hotmail.com",
    "marioheyn@gmail.com",
    "miejaz_@hotmail.com",
    "pyredes@hotmail.com",
    "mgparaguay@hotmail.com",
    "licitaciones@mastersoft.com.py",
    "imprenta.grafinet@gmail.com",
    "mba@mba.com.py",
    "mercedescardozorojas@gmail.com",
    "wildmac@tigo.com.py",
    "scolman@rieder.net.py",
    "licitacionesmrainformatica20@gmail.com",
    "miguelcmcf@gmail.com",
    "richardvhr@hotmail.com",
    "vivicarbini86@gmail.com",
    "natymiers@hotmail.com",
    "bado.i@hotmail.com",
    "licitaciones@multigraph.com.py",
    "nel.ngf@gmail.com",
    "grafisolcde@gmail.com",
    "unisoft.instituto@gmail.com",
    "ogaservicios6@gmail.com",
    "digitalonlinepy@gmail.com",
    "luzbaez@netsys.edu.py",
    "administracion@netvision.com.py",
    "licitaciones@nw.com.py",
    "leopoldo.poletti@nts.com.py",
    "info@nexter.com.py",
    "info@nexus.com.py",
    "lizcomercial2020@gmail.com",
    "dnsrl@hotmail.com",
    "union.provisionyservicios@gmail.com",
    "licitaciones@oc.com.py",
    "fabiana.gimenez@py.pandasecurity.com",
    "ovatsug66@gmail.com",
    "info@fisc.com.py",
    "pedromarecos2384@htomail.com",
    "INFO.DIOSCELL@GMAIL.COM",
    "jireh.repuestos@hotmail.com",
    "pedsan7@gmail.com",
    "pverasil@hotmail.com",
    "dmartinez@planet.com.py",
    "admin@portsystem.com.py",
    "prospersrl@hotmail.com",
    "rodrigo.minardi@prototipopy.com",
    "eom@toba.com.ve",
    "licitaciones@publitex.com.py",
    "licitaciones@solvan.com.py",
    "cuencarafa@hotmail.com",
    "raquel_amarilla_ocampos@hotmail.com",
    "rBk.caceres.saguier@hotmail.com",
    "rcestudioconta@gmail.com",
    "vamospormas@vamospormaspy.com",
    "vaneglez_88@hotmail.com",
    "robertovillalba588@hotmail.com",
    "VILLADAVALOS@HOTMAIL.COM",
    "contaassrl@gmail.com",
    "rchfox@dataworks.com.py",
    "licitaciones@romis.com.py",
    "cipollaroque@hotmail.com",
    "INFOMINGA16@GMAIL.COM",
    "kasugayasociados@hotmail.com",
    "sere_miro73@hotmail.com",
    "rudi@rbmmontajes.com",
    "rudy@infoseg.net.py",
    "samasg.py@gmail.com",
    "lylasociados@live.com",
    "zulma.quinonez@gmail.com",
    "maximiliano@santcoventure.com",
    "aseconstudi@gmail.com",
    "ventasinfosystems@gmail.com",
    "sergiomartinez181@gmail.com",
    "administracion@tenondete.com",
    "SERVING.SA@HOTMAIL.COM",
    "info@sysi.com.py",
    "walid.kadhim@dfinetec.com.py",
    "mundoexpress73@gmail.com",
    "info@simgia.com",
    "comercial.py@siscotec.com",
    "sgodoy@sisteco.com.py",
    "administracion@softec.com.py",
    "ivarg@radiomagic.com.py",
    "synergy@synergy.com.py",
    "tainy-s-r-l-@live.com",
    "contacto@techenterprise.com.py",
    "carmen@technoamerican.com.py",
    "tecnicorparaguays.a@gmail.com",
    "leslieg@tecnochaco.com.py",
    "licitaciones@tecnolab.com.py",
    "contabilidad@tecnoservice.com.py",
    "agonzalez@temara.com.py",
    "GRAFICALALUQUENA@HOTMAIL.COM",
    "jpardo@thederby.com.py",
    "tileria@tileria.com.py",
    "tips@tips.com.py",
    "jose.t@toddogroup.com.py",
    "dani_adrg@hotmail.com",
    "tresreyes@tresreyes.com.py",
    "tytsa.energia@hotmail.com",
    "servimaqcopiadoras@gmail.com",
    "graniparpy@gmail.com",
    "presiblanco@hotmail.com",
    "vhcarreras@gmail.com",
    "MIRANDAVIC82@HOTMAIL.COM",
    "vidal280484@hotmail.com",
    "videlsa.adm@gmail.com",
    "viktoriussa@hotmail.com",
    "info@efirma.com.py",
    "sanfermin57@hotmail.com",
    "licitacionesvital88@gmail.com",
    "winnetpy@gmail.com",
    "benitezrojasa@gmail.com",
    "rosagarcia7@gmail.com",
    "zugaleria@yahoo.com",
    "emprendimientosfbc@gmail.com",
    "acaupsventas@hotmail.es",
    "maidanaculturalpy@live.com",
    "alextlorenz@gmail.com",
    "andrea-lafarja@hotmail.com",
    "juliosanchez.graficacastillo@gmail.com",
    "ventas@aycom.com.py",
    "baylandgroup08@gmail.com",
    "bm.electrodomesticos@hotmail.com",
    "bruno@filmat.com.py",
    "licitaciones@bypar.com.py",
    "ventas@carvaz.com.py",
    "skohan@catatrepa.com",
    "cao2871@hotmail.com",
    "cesarortizbaez@hotmail.com",
    "claudiocuenca06@hotmail.com",
    "esanchezg@datamex.com.py",
    "info@banpar.com.py",
    "gobierno@tigo.com.py",
    "cmgviera@hotmail.com",
    "contacto@criterion.com.py",
    "robertorubin@dato.com.py",
    "licitaciones@deltanet.com.py",
    "dguglio@rieder.net.py",
    "ditec@ditec.com.py",
    "douglas@si.net.py",
    "filibert@itacom.com.py",
    "motorepuestos-carlos@hotmail.com",
    "bioslicitaciones@gmail.com",
    "egproyectosyconstrucciones@hotmail.com",
    "central@aesa.com.py",
    "contacto@es.com.py",
    "licitaciones@esteroguazu.com",
    "andrea.paniagua@ethicalshields.com.py",
    "ferr_santaclarasrl@hotmail.com",
    "info@geomarket.com.py",
    "presidencia@green-group-sa.com",
    "greenville@gyfconsultores.com",
    "gcampuzano@gcingenieria.com.py",
    "administracion@gestecner.com",
    "grepsa2@yahoo.com",
    "info@gh.com.py",
    "grupojmsav@gmail.com",
    "hecenja@hotmail.com",
    "breul.gundolf@gmail.com",
    "licitaciones@hpti.com.py",
    "licitaciones@imese.com.py",
    "lizcarolinae@gmail.com",
    "victor@idl.com.py",
    "licitaciones@indopar.com.py",
    "gerencia@fullcolor.com.py",
    "anamaria@infomaster.com.py",
    "info-py@itc-e.com",
    "corporativogce@gmail.com",
    "santiago@iides.com.py",
    "administracion@itacomgroup.com",
    "gerencia@infomercio.com.py",
    "jorgesilvero@gmail.com",
    "laura@folklore.com.py",
    "licitaciones@interpro.com.py",
    "gleon@latecsa.com",
    "laurbelicitaciones@gmail.com",
    "licitaciones@localizapy.com",
    "johanna.maassen@macom.com.py",
    "mcarrera@marcar.com.py",
    "gerencia@addario.com.py",
    "mrtieppo_91@hotmail.com",
    "servimar_serviciosderefrigeracion@hotmail.com",
    "mariliaindustrial.srl@gmail.com",
    "joseburgosvalinoti@hotmail.com",
    "nelson@mca.com.py",
    "gerencia@megaofficesrl.com",
    "megaservicesrl@gmail.com",
    "neroco1@gmail.com",
    "nmolinas07@hotmail.com",
    "licitaciones@netsun.com.py",
    "licitacion@officecompu.com.py",
    "extintores.oxipar@gmail.com",
    "licitaciones@guaira.com.py",
    "licitaciones.pyinsumos@gmail.com",
    "pcgbycomerciales012@gmail.com",
    "info@pcstock.com.py",
    "aguayo_perez@yahoo.com",
    "gerencia@prodetec.com.py",
    "provetec@provetec.com.py",
    "mk5ramon@hotmail.com",
    "clinicarf2017.taller@gmail.com",
    "gerencia_ventas@realinvest.com.py",
    "amancioarevalost@hotmail.com",
    "tatterde88@gmail.com",
    "licitaciones@oficompras.com.py",
    "sdpaez@gmail.com",
    "info@sda.com.py",
    "comercial@sertel.com.py",
    "servisys@servisys.com.py",
    "contacto@yatyta.com.py",
    "tramitesv@outlook.com",
    "info@san.com.py",
    "tecnicat@tecnicat.com.py",
    "flavia@teixeira.com.py",
    "fabian.fernandez@tiaxiom.com",
    "tpingenieriasrl@gmail.com",
    "contacto@twisted.com.py",
    "licitaciones@vgoingenieria.com",
    "gsmserviciospy@gmail.com",
    "sistemasn-muebles@hotmail.com",
    "ventas@spezziniimport.com.py",
    "virtualinformaticasa@gmail.com",
    "axionbogado@hotmail.com",
    "staff@vtg.com.py",
    "emigdio@mxparaguay.com",
    "ysapygroupsa@hotmail.com"
    
        // ^^^ FIM DA LISTA ^^^
    );
 
        // Quantidade de leads que recebem o e-mail por dia
    private static final int LEADS_DAILY_BATCH_SIZE = 120;

    public void sendMarketingEmailToCandidateLeadsBatch(String subject) throws IOException {
        // Remove e-mails repetidos (ignorando maiusculas/minusculas) mantendo a ordem da lista
        List<String> leads = CANDIDATE_LEAD_EMAILS.stream()
                .map(e -> e.trim().toLowerCase())
                .distinct()
                .toList();

        if (leads.isEmpty()) {
            log.warn("Lista de candidatos lead vazia, nada a enviar.");
            return;
        }

        int totalBatches = (int) Math.ceil((double) leads.size() / LEADS_DAILY_BATCH_SIZE);

        // Um lote diferente por dia, rodando em ciclo: ao terminar a lista, recomeca do primeiro lote
        long today = LocalDate.now(ZoneId.of("America/Sao_Paulo")).toEpochDay();
        int batchIndex = (int) (today % totalBatches);

        int from = batchIndex * LEADS_DAILY_BATCH_SIZE;
        int to = Math.min(from + LEADS_DAILY_BATCH_SIZE, leads.size());
        List<String> batch = leads.subList(from, to);

        String template = loadTemplate("marketingCandidateMentorships.html");

        log.info("Enviando lote {} de {} para candidatos lead ({} e-mails)...", batchIndex + 1, totalBatches, batch.size());

        int sent = 0;
        for (String email : batch) {
            try {
                sendEmail(email, subject, template);
                sent++;
                log.info("Marketing candidato lead enviado: {}", email);
            } catch (Exception e) {
                log.error("Erro ao enviar para candidato lead {}: {}", email, e.getMessage());
            }
        }

        log.info("Lote {} de {} concluido: {} de {} e-mails enviados.", batchIndex + 1, totalBatches, sent, batch.size());
    }
}
