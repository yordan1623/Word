package com.example.domain.engine

import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.ListStyleType
import com.example.domain.model.MarginPreset
import com.example.domain.model.PERUVIAN_FORM_NOTICE
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.PeruvianFormInput
import com.example.domain.model.PeruvianFormType
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.ui.theme.DocumentFonts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Generates clean, editable Peruvian administrative & CV documents (Solicitud, Carta poder,
 * Declaración jurada, Currículum) with signature space and without inventing laws or entity requirements.
 */
object PeruvianDocumentGenerator {

    private val bodyFmt = TextStyleFormat(
        fontFamily = DocumentFonts.CALIBRI,
        fontSizePt = 11.5f,
        textColorArgb = 0xFF1A1C20L
    )
    private val boldFmt = bodyFmt.copy(isBold = true)
    private val titleFmt = TextStyleFormat(
        fontFamily = DocumentFonts.CALIBRI,
        fontSizePt = 14f,
        isBold = true,
        textColorArgb = 0xFF1A1C20L
    )
    private val sectionFmt = TextStyleFormat(
        fontFamily = DocumentFonts.CALIBRI,
        fontSizePt = 12f,
        isBold = true,
        textColorArgb = 0xFF1F497DL
    )
    private val subtleNoteFmt = TextStyleFormat(
        fontFamily = DocumentFonts.CALIBRI,
        fontSizePt = 9.5f,
        isItalic = true,
        textColorArgb = 0xFF535D6BL
    )

    fun defaultTodaySpanish(): String {
        val sdf = SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-PE"))
        return sdf.format(Date())
    }

    fun generate(input: PeruvianFormInput): DocumentModel {
        val now = System.currentTimeMillis()
        val cleanName = input.fullName.trim()
        val shortSlug = cleanName
            .split(Regex("\\s+"))
            .take(2)
            .joinToString("_")
            .replace(Regex("[^a-zA-Z0-9áéíóúÁÉÍÓÚñÑ_-]"), "")
            .ifBlank { "Documento" }
        val fileName = "${input.formType.defaultFilePrefix}_${shortSlug}.docx"

        val blocks = when (input.formType) {
            PeruvianFormType.SOLICITUD -> buildSolicitudBlocks(input)
            PeruvianFormType.CARTA_PODER -> buildCartaPoderBlocks(input)
            PeruvianFormType.DECLARACION_JURADA -> buildDeclaracionJuradaBlocks(input)
            PeruvianFormType.CURRICULUM -> buildCurriculumBlocks(input)
        }

        return DocumentModel(
            id = UUID.randomUUID().toString(),
            title = fileName,
            language = "Español (Perú)",
            pageSetup = PageSetup(
                marginPreset = MarginPreset.NORMAL,
                orientation = PageOrientation.PORTRAIT,
                pageSize = PageSizePreset.A4
            ),
            blocks = blocks,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun buildSolicitudBlocks(input: PeruvianFormInput): List<DocumentBlock> {
        val name = input.fullName.trim()
        val dni = input.dni.trim()
        val address = input.address.trim()
        val recipient = input.recipientNameOrRole.trim()
        val entity = input.entityName.trim()
        val sumilla = input.subjectOrSumilla.trim()
        val body = input.reasonOrBody.trim()
        val city = input.city.trim()
        val date = input.dateText.trim()
        val contactSuffix = buildContactLine(input.phone, input.email)

        val blocks = mutableListOf<DocumentBlock>(
            ParagraphBlock(
                runs = listOf(
                    TextRun("SUMILLA: ", boldFmt),
                    TextRun(sumilla, bodyFmt)
                ),
                alignment = TextAlignment.RIGHT,
                lineSpacing = 1.15f,
                spaceAfterDp = 14f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("SEÑOR(A): ${recipient.uppercase(Locale.forLanguageTag("es-PE"))}", boldFmt)),
                alignment = TextAlignment.LEFT,
                spaceAfterDp = 2f
            ),
            ParagraphBlock(
                runs = listOf(TextRun(entity.uppercase(Locale.forLanguageTag("es-PE")), boldFmt)),
                alignment = TextAlignment.LEFT,
                spaceAfterDp = 2f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("Presente.-", bodyFmt)),
                alignment = TextAlignment.LEFT,
                spaceAfterDp = 14f
            ),
            ParagraphBlock(
                runs = listOf(
                    TextRun("Yo, ", bodyFmt),
                    TextRun(name, boldFmt),
                    TextRun(", identificado(a) con DNI N.º ", bodyFmt),
                    TextRun(dni, boldFmt),
                    TextRun(", con domicilio en ", bodyFmt),
                    TextRun(address, bodyFmt),
                    TextRun(
                        if (contactSuffix.isNotEmpty()) ", $contactSuffix, ante usted me presento y expongo:"
                        else ", ante usted me presento y expongo:",
                        bodyFmt
                    )
                ),
                alignment = TextAlignment.JUSTIFY,
                lineSpacing = 1.3f,
                spaceAfterDp = 10f
            )
        )

        body.split('\n').filter { it.isNotBlank() }.forEach { paragraphText ->
            blocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(paragraphText.trim(), bodyFmt)),
                    alignment = TextAlignment.JUSTIFY,
                    lineSpacing = 1.3f,
                    spaceAfterDp = 10f
                )
            )
        }

        blocks.addAll(
            listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("POR LO EXPUESTO:", boldFmt)),
                    alignment = TextAlignment.LEFT,
                    spaceBeforeDp = 4f,
                    spaceAfterDp = 4f
                ),
                ParagraphBlock(
                    runs = listOf(
                        TextRun(
                            "Solicito a usted se sirva atender mi pedido conforme corresponda.",
                            bodyFmt
                        )
                    ),
                    alignment = TextAlignment.JUSTIFY,
                    lineSpacing = 1.3f,
                    spaceAfterDp = 14f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("$city, $date", bodyFmt)),
                    alignment = TextAlignment.RIGHT,
                    spaceAfterDp = 22f
                )
            )
        )

        blocks.addAll(buildSignatureBlocks(signerName = name, signerDni = dni, roleLabel = "Firma del solicitante", includeFingerprint = true))
        blocks.add(buildNoticeBlock())
        return blocks
    }

    private fun buildCartaPoderBlocks(input: PeruvianFormInput): List<DocumentBlock> {
        val grantor = input.fullName.trim()
        val grantorDni = input.dni.trim()
        val grantorAddress = input.address.trim()
        val proxy = input.proxyFullName.trim()
        val proxyDni = input.proxyDni.trim()
        val proxyAddress = input.proxyAddress.trim()
        val entity = input.entityName.trim()
        val reason = input.reasonOrBody.trim()
        val city = input.city.trim()
        val date = input.dateText.trim()

        val proxyAddressClause = if (proxyAddress.isNotEmpty()) ", con domicilio en $proxyAddress," else ","

        val blocks = mutableListOf<DocumentBlock>(
            ParagraphBlock(
                runs = listOf(TextRun("CARTA PODER", titleFmt)),
                styleType = ParagraphStyleType.HEADING_1,
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 14f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("$city, $date", bodyFmt)),
                alignment = TextAlignment.RIGHT,
                spaceAfterDp = 12f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("Dirigido a: $entity", boldFmt)),
                alignment = TextAlignment.LEFT,
                spaceAfterDp = 12f
            ),
            ParagraphBlock(
                runs = listOf(
                    TextRun("Por medio de la presente, yo, ", bodyFmt),
                    TextRun(grantor, boldFmt),
                    TextRun(", identificado(a) con DNI N.º ", bodyFmt),
                    TextRun(grantorDni, boldFmt),
                    TextRun(", con domicilio en ", bodyFmt),
                    TextRun(grantorAddress, bodyFmt),
                    TextRun(", otorgo poder a favor de ", bodyFmt),
                    TextRun(proxy, boldFmt),
                    TextRun(", identificado(a) con DNI N.º ", bodyFmt),
                    TextRun(proxyDni, boldFmt),
                    TextRun(proxyAddressClause, bodyFmt),
                    TextRun(" para que en mi nombre y representación realice las gestiones correspondientes ante ", bodyFmt),
                    TextRun(entity, boldFmt),
                    TextRun(" respecto a lo siguiente:", bodyFmt)
                ),
                alignment = TextAlignment.JUSTIFY,
                lineSpacing = 1.3f,
                spaceAfterDp = 10f
            )
        )

        reason.split('\n').filter { it.isNotBlank() }.forEach { line ->
            blocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(line.trim(), bodyFmt)),
                    alignment = TextAlignment.JUSTIFY,
                    lineSpacing = 1.3f,
                    spaceAfterDp = 10f
                )
            )
        }

        blocks.add(
            ParagraphBlock(
                runs = listOf(
                    TextRun(
                        "Firmo la presente en señal de conformidad y autorización para los fines pertinentes.",
                        bodyFmt
                    )
                ),
                alignment = TextAlignment.JUSTIFY,
                lineSpacing = 1.3f,
                spaceAfterDp = 24f
            )
        )

        blocks.addAll(buildSignatureBlocks(signerName = grantor, signerDni = grantorDni, roleLabel = "Poderdante (quien otorga el poder)", includeFingerprint = true))
        blocks.add(buildNoticeBlock())
        return blocks
    }

    private fun buildDeclaracionJuradaBlocks(input: PeruvianFormInput): List<DocumentBlock> {
        val name = input.fullName.trim()
        val dni = input.dni.trim()
        val address = input.address.trim()
        val entity = input.entityName.trim()
        val subject = input.subjectOrSumilla.trim()
        val declarationText = input.reasonOrBody.trim()
        val city = input.city.trim()
        val date = input.dateText.trim()

        val blocks = mutableListOf<DocumentBlock>(
            ParagraphBlock(
                runs = listOf(TextRun("DECLARACIÓN JURADA", titleFmt)),
                styleType = ParagraphStyleType.HEADING_1,
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 4f
            ),
            ParagraphBlock(
                runs = listOf(TextRun(subject.uppercase(Locale.forLanguageTag("es-PE")), boldFmt)),
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 14f
            ),
            ParagraphBlock(
                runs = listOf(
                    TextRun("Dirigido a: ", boldFmt),
                    TextRun(entity, bodyFmt)
                ),
                alignment = TextAlignment.LEFT,
                spaceAfterDp = 12f
            ),
            ParagraphBlock(
                runs = listOf(
                    TextRun("Yo, ", bodyFmt),
                    TextRun(name, boldFmt),
                    TextRun(", identificado(a) con DNI N.º ", bodyFmt),
                    TextRun(dni, boldFmt),
                    TextRun(", con domicilio actual en ", bodyFmt),
                    TextRun(address, bodyFmt),
                    TextRun(", declaro bajo juramento lo siguiente:", bodyFmt)
                ),
                alignment = TextAlignment.JUSTIFY,
                lineSpacing = 1.3f,
                spaceAfterDp = 10f
            )
        )

        declarationText.split('\n').filter { it.isNotBlank() }.forEach { line ->
            blocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(line.trim(), bodyFmt)),
                    alignment = TextAlignment.JUSTIFY,
                    lineSpacing = 1.3f,
                    spaceAfterDp = 10f
                )
            )
        }

        blocks.addAll(
            listOf(
                ParagraphBlock(
                    runs = listOf(
                        TextRun(
                            "Manifiesto que la información consignada en el presente documento es veraz y asumo la responsabilidad que corresponda en caso de comprobarse falsedad.",
                            bodyFmt
                        )
                    ),
                    alignment = TextAlignment.JUSTIFY,
                    lineSpacing = 1.3f,
                    spaceAfterDp = 14f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("$city, $date", bodyFmt)),
                    alignment = TextAlignment.RIGHT,
                    spaceAfterDp = 24f
                )
            )
        )

        blocks.addAll(buildSignatureBlocks(signerName = name, signerDni = dni, roleLabel = "Firma del declarante", includeFingerprint = true))
        blocks.add(buildNoticeBlock())
        return blocks
    }

    private fun buildCurriculumBlocks(input: PeruvianFormInput): List<DocumentBlock> {
        val name = input.fullName.trim()
        val dni = input.dni.trim()
        val address = input.address.trim()
        val city = input.city.trim()
        val phone = input.phone.trim()
        val email = input.email.trim()
        val profile = input.professionalProfile.trim()
        val education = input.education.trim()
        val experience = input.workExperience.trim()
        val skills = input.skillsAndLanguages.trim()
        val date = input.dateText.trim()

        val blocks = mutableListOf<DocumentBlock>(
            ParagraphBlock(
                runs = listOf(TextRun(name.uppercase(Locale.forLanguageTag("es-PE")), titleFmt.copy(fontSizePt = 16f, textColorArgb = 0xFF1F497DL))),
                styleType = ParagraphStyleType.HEADING_1,
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 4f
            ),
            ParagraphBlock(
                runs = listOf(
                    TextRun("DNI: $dni  ·  $city  ·  Tel.: $phone  ·  $email", bodyFmt.copy(fontSizePt = 10.5f, textColorArgb = 0xFF475569L))
                ),
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 2f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("Domicilio: $address", bodyFmt.copy(fontSizePt = 10.5f, textColorArgb = 0xFF475569L))),
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 8f
            ),
            DividerBlock(),
            ParagraphBlock(
                runs = listOf(TextRun("PERFIL PROFESIONAL", sectionFmt)),
                styleType = ParagraphStyleType.HEADING_2,
                spaceBeforeDp = 6f,
                spaceAfterDp = 4f
            ),
            ParagraphBlock(
                runs = listOf(TextRun(profile, bodyFmt)),
                alignment = TextAlignment.JUSTIFY,
                lineSpacing = 1.25f,
                spaceAfterDp = 10f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("FORMACIÓN ACADÉMICA", sectionFmt)),
                styleType = ParagraphStyleType.HEADING_2,
                spaceBeforeDp = 4f,
                spaceAfterDp = 4f
            )
        )

        education.split('\n').filter { it.isNotBlank() }.forEach { line ->
            blocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(line.trim(), bodyFmt)),
                    listType = ListStyleType.BULLET,
                    lineSpacing = 1.2f,
                    spaceAfterDp = 4f
                )
            )
        }

        blocks.add(
            ParagraphBlock(
                runs = listOf(TextRun("EXPERIENCIA LABORAL", sectionFmt)),
                styleType = ParagraphStyleType.HEADING_2,
                spaceBeforeDp = 8f,
                spaceAfterDp = 4f
            )
        )
        experience.split('\n').filter { it.isNotBlank() }.forEach { line ->
            blocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun(line.trim(), bodyFmt)),
                    listType = ListStyleType.BULLET,
                    lineSpacing = 1.2f,
                    spaceAfterDp = 4f
                )
            )
        }

        if (skills.isNotEmpty()) {
            blocks.add(
                ParagraphBlock(
                    runs = listOf(TextRun("HABILIDADES E IDIOMAS", sectionFmt)),
                    styleType = ParagraphStyleType.HEADING_2,
                    spaceBeforeDp = 8f,
                    spaceAfterDp = 4f
                )
            )
            skills.split('\n').filter { it.isNotBlank() }.forEach { line ->
                blocks.add(
                    ParagraphBlock(
                        runs = listOf(TextRun(line.trim(), bodyFmt)),
                        listType = ListStyleType.BULLET,
                        lineSpacing = 1.2f,
                        spaceAfterDp = 4f
                    )
                )
            }
        }

        blocks.add(
            ParagraphBlock(
                runs = listOf(TextRun("$city, $date", bodyFmt)),
                alignment = TextAlignment.RIGHT,
                spaceBeforeDp = 12f,
                spaceAfterDp = 18f
            )
        )
        blocks.addAll(buildSignatureBlocks(signerName = name, signerDni = dni, roleLabel = "Firma del titular", includeFingerprint = false))
        blocks.add(buildNoticeBlock())
        return blocks
    }

    private fun buildSignatureBlocks(
        signerName: String,
        signerDni: String,
        roleLabel: String,
        includeFingerprint: Boolean
    ): List<DocumentBlock> {
        val list = mutableListOf<DocumentBlock>(
            ParagraphBlock(
                runs = listOf(TextRun("________________________________________", bodyFmt)),
                alignment = TextAlignment.CENTER,
                spaceBeforeDp = 14f,
                spaceAfterDp = 2f
            ),
            ParagraphBlock(
                runs = listOf(TextRun(signerName, boldFmt)),
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 2f
            ),
            ParagraphBlock(
                runs = listOf(TextRun("DNI N.º $signerDni", bodyFmt)),
                alignment = TextAlignment.CENTER,
                spaceAfterDp = 2f
            ),
            ParagraphBlock(
                runs = listOf(TextRun(roleLabel, subtleNoteFmt)),
                alignment = TextAlignment.CENTER,
                spaceAfterDp = if (includeFingerprint) 8f else 14f
            )
        )
        if (includeFingerprint) {
            list.add(
                ParagraphBlock(
                    runs = listOf(TextRun("[ Huella digital ]", subtleNoteFmt)),
                    alignment = TextAlignment.CENTER,
                    spaceAfterDp = 14f
                )
            )
        }
        return list
    }

    private fun buildNoticeBlock(): DocumentBlock = ParagraphBlock(
        runs = listOf(TextRun("Aviso: $PERUVIAN_FORM_NOTICE.", subtleNoteFmt)),
        alignment = TextAlignment.LEFT,
        spaceBeforeDp = 10f,
        spaceAfterDp = 4f
    )

    private fun buildContactLine(phone: String, email: String): String {
        val parts = mutableListOf<String>()
        if (phone.isNotBlank()) parts.add("teléfono ${phone.trim()}")
        if (email.isNotBlank()) parts.add("correo ${email.trim()}")
        return parts.joinToString(" y ")
    }
}
