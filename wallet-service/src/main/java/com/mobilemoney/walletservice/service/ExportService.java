// [file name]: ExportService.java
package com.mobilemoney.walletservice.service;

import com.mobilemoney.walletservice.dto.AgentCommissionResponse;
import com.mobilemoney.walletservice.dto.TransactionResponse;
import com.opencsv.CSVWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
public class ExportService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_ONLY_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");


    public String exportTransactionsToCSV(List<TransactionResponse> transactions) {
        try (StringWriter writer = new StringWriter();
             CSVWriter csvWriter = new CSVWriter(writer,
                     CSVWriter.DEFAULT_SEPARATOR,
                     CSVWriter.NO_QUOTE_CHARACTER,
                     CSVWriter.DEFAULT_ESCAPE_CHARACTER,
                     CSVWriter.DEFAULT_LINE_END)) {

            // En-têtes CSV
            String[] header = {
                    "ID Transaction", "Type", "Montant (BIF)", "Frais (BIF)", "Montant Net (BIF)",
                    "Phone Expéditeur", "Phone Destinataire", "Phone Agent", "Statut",
                    "Date", "Description"
            };
            csvWriter.writeNext(header);

            // Données
            for (TransactionResponse transaction : transactions) {
                String[] row = {
                        String.valueOf(transaction.idTransaction()),
                        transaction.type(),
                        transaction.montant().toPlainString(),
                        transaction.frais().toPlainString(),
                        transaction.montantNet().toPlainString(),
                        transaction.senderPhone() != null ? transaction.senderPhone() : "",
                        transaction.receiverPhone() != null ? transaction.receiverPhone() : "",
                        transaction.agentPhone() != null ? transaction.agentPhone() : "",
                        transaction.status(),
                        transaction.date().format(DATE_FORMATTER),
                        transaction.description() != null ? transaction.description() : ""
                };
                csvWriter.writeNext(row);
            }

            log.info("📊 Export CSV transactions: {} lignes", transactions.size());
            return writer.toString();

        } catch (Exception e) {
            log.error("❌ Erreur export CSV transactions: {}", e.getMessage());
            throw new ExportException("Erreur lors de l'export CSV des transactions");
        }
    }

    public String exportCommissionsToCSV(AgentCommissionResponse commissionResponse) {
        try (StringWriter writer = new StringWriter();
             CSVWriter csvWriter = new CSVWriter(writer,
                     CSVWriter.DEFAULT_SEPARATOR,
                     CSVWriter.NO_QUOTE_CHARACTER,
                     CSVWriter.DEFAULT_ESCAPE_CHARACTER,
                     CSVWriter.DEFAULT_LINE_END)) {

            // En-têtes CSV
            String[] header = {
                    "ID Commission", "ID Transaction", "Type", "Montant (BIF)", "Date", "Statut"
            };
            csvWriter.writeNext(header);

            // Données des commissions
            for (AgentCommissionResponse.CommissionDetail commission : commissionResponse.commissions()) {
                String[] row = {
                        String.valueOf(commission.idCommission()),
                        String.valueOf(commission.idTransaction()),
                        commission.type(),
                        commission.montant().toPlainString(),
                        commission.date().format(DATE_ONLY_FORMATTER),
                        commission.status()
                };
                csvWriter.writeNext(row);
            }

            // Résumé
            csvWriter.writeNext(new String[]{""});
            csvWriter.writeNext(new String[]{"RÉSUMÉ"});
            csvWriter.writeNext(new String[]{"Agent ID", String.valueOf(commissionResponse.idAgent())});
            csvWriter.writeNext(new String[]{"Code Agent", commissionResponse.codeAgent()});
            csvWriter.writeNext(new String[]{"Total Gagné (BIF)", commissionResponse.totalEarned().toPlainString()});
            csvWriter.writeNext(new String[]{"Total Payé (BIF)", commissionResponse.totalPaid().toPlainString()});
            csvWriter.writeNext(new String[]{"En Attente (BIF)", commissionResponse.pending().toPlainString()});
            csvWriter.writeNext(new String[]{"Période",
                    commissionResponse.period().start() + " à " + commissionResponse.period().end()});

            log.info("📊 Export CSV commissions: {} lignes pour agent {}",
                    commissionResponse.commissions().size(), commissionResponse.idAgent());
            return writer.toString();

        } catch (Exception e) {
            log.error("❌ Erreur export CSV commissions: {}", e.getMessage());
            throw new ExportException("Erreur lors de l'export CSV des commissions");
        }
    }


    public String generateTransactionSummaryCSV(List<TransactionResponse> transactions,
                                                BigDecimal totalVolume, BigDecimal totalFees) {
        try (StringWriter writer = new StringWriter();
             CSVWriter csvWriter = new CSVWriter(writer)) {

            // En-tête du résumé
            csvWriter.writeNext(new String[]{"RAPPORT DE TRANSACTIONS"});
            csvWriter.writeNext(new String[]{"Date de génération", java.time.LocalDateTime.now().format(DATE_FORMATTER)});
            csvWriter.writeNext(new String[]{"Nombre de transactions", String.valueOf(transactions.size())});
            csvWriter.writeNext(new String[]{"Volume total (BIF)", totalVolume.toPlainString()});
            csvWriter.writeNext(new String[]{"Frais totaux (BIF)", totalFees.toPlainString()});
            csvWriter.writeNext(new String[]{""});

            // Détails
            String[] header = {"ID", "Type", "Montant", "Frais", "Statut", "Date"};
            csvWriter.writeNext(header);

            for (TransactionResponse transaction : transactions) {
                String[] row = {
                        String.valueOf(transaction.idTransaction()),
                        transaction.type(),
                        transaction.montant().toPlainString(),
                        transaction.frais().toPlainString(),
                        transaction.status(),
                        transaction.date().format(DATE_FORMATTER)
                };
                csvWriter.writeNext(row);
            }

            return writer.toString();

        } catch (Exception e) {
            log.error("❌ Erreur génération rapport CSV: {}", e.getMessage());
            throw new ExportException("Erreur lors de la génération du rapport");
        }
    }

    // Exception métier
    public static class ExportException extends RuntimeException {
        public ExportException(String message) { super(message); }
    }
}