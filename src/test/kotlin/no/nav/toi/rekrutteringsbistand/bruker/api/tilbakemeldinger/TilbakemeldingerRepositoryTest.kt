package no.nav.toi.rekrutteringsbistand.bruker.api.tilbakemeldinger

import no.nav.toi.rekrutteringsbistand.bruker.api.TestRunningApplication
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.time.LocalDateTime
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TilbakemeldingerRepositoryTest : TestRunningApplication() {

    lateinit var tilbakemeldingerRepository: TilbakemeldingerRepository
    lateinit var dataSource: DataSource

    // Testdata for å slippe å definere tilbakemeldinger i hver test
    private val tilbakemeldingMedNavn = Tilbakemelding(
        navn = "A123456",
        tilbakemelding = "Savner filter på arbeidssted",
        kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF,
    )

    private val annenTilbakemeldingMedNavn = Tilbakemelding(
        navn = "B123456",
        tilbakemelding = "Vanskelig å finne stillingsoppdrag",
        kategori = TilbakemeldingKategori.STILLINGSOPPDRAG,
    )

    private val anonymTilbakemelding = Tilbakemelding(
        navn = null,
        tilbakemelding = "Anonym tilbakemelding",
        kategori = TilbakemeldingKategori.ANNET,
    )

    private val behandletTilbakemelding = Tilbakemelding(
        navn = "C123456",
        tilbakemelding = "Ønsker eksport til Excel",
        kategori = TilbakemeldingKategori.STILLINGSOPPDRAG,
        status = TilbakemeldingStatus.VURDERING,
        trelloLenke = "https://trello.com/c/x",
    )

    private val ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES = 2.toLong()

    @BeforeAll
    fun setup() {
        dataSource = appCtx.dataSource
        tilbakemeldingerRepository = TilbakemeldingerRepository(dataSource)
    }

    @AfterEach
    fun cleanup() {
        testDatabase.slettAlleTilbakemeldinger()
    }

    @Test
    fun `Skal kunne opprette en tilbakemelding`() {
        val tilbakemelding = Tilbakemelding(
            navn = "Test Testesen",
            tilbakemelding = "Dette er en tilbakemelding",
            kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF,
        )
        val lagret = tilbakemeldingerRepository.opprett(tilbakemelding)

        assertEquals(tilbakemelding.navn, lagret.navn)
        assertEquals(tilbakemelding.tilbakemelding, lagret.tilbakemelding)
        assertEquals(tilbakemelding.kategori, lagret.kategori)
        assertEquals(TilbakemeldingStatus.NY, lagret.status)
    }

    @Test
    fun `Skal kunne opprette en tilbakemelding med navn null`() {
        val tilbakemelding = Tilbakemelding(
            navn = null,
            tilbakemelding = "Anonym tilbakemelding",
            kategori = TilbakemeldingKategori.ANNET,
        )
        val lagret = tilbakemeldingerRepository.opprett(tilbakemelding)

        assertEquals(null, lagret.navn)
        assertEquals(tilbakemelding.tilbakemelding, lagret.tilbakemelding)
    }

    @Test
    fun `Skal kunne hente tilbakemeldinger med paginering`() {
        val t1 = Tilbakemelding(
            navn = "Bruker 1",
            tilbakemelding = "Første tilbakemelding",
            kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF,
        )
        val t2 = Tilbakemelding(
            navn = "Bruker 2",
            tilbakemelding = "Andre tilbakemelding",
            kategori = TilbakemeldingKategori.STILLINGSOPPDRAG,
        )
        tilbakemeldingerRepository.opprett(t1)
        tilbakemeldingerRepository.opprett(t2)

        val (side1, totalt) = tilbakemeldingerRepository.hentSide(1, 25)

        assertEquals(2, totalt)
        assertEquals(2, side1.size)
        assertTrue(side1.any { it.tilbakemelding == t1.tilbakemelding })
        assertTrue(side1.any { it.tilbakemelding == t2.tilbakemelding })
    }

    @Test
    fun `Skal returnere riktig side ved paginering`() {
        repeat(3) { i ->
            tilbakemeldingerRepository.opprett(
                Tilbakemelding(
                    navn = "Bruker $i",
                    tilbakemelding = "Tilbakemelding $i",
                    kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF,
                )
            )
        }

        val (side1, totalt1) = tilbakemeldingerRepository.hentSide(1, 2)
        val (side2, totalt2) = tilbakemeldingerRepository.hentSide(2, 2)

        assertEquals(3, totalt1)
        assertEquals(2, side1.size)
        assertEquals(3, totalt2)
        assertEquals(1, side2.size)
    }

    @Test
    fun `Skal filtrere bort avviste og fullforte tilbakemeldinger naar visAlle er false`() {
        val ny = tilbakemeldingerRepository.opprett(
            Tilbakemelding(navn = "A", tilbakemelding = "Ny", kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF)
        )
        val avvist = tilbakemeldingerRepository.opprett(
            Tilbakemelding(navn = "B", tilbakemelding = "Avvist", kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF)
        )
        val fullfort = tilbakemeldingerRepository.opprett(
            Tilbakemelding(navn = "C", tilbakemelding = "Fullført", kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF)
        )
        tilbakemeldingerRepository.oppdater(avvist.id, TilbakemeldingOppdaterRequest(avvist.kategori, null, TilbakemeldingStatus.AVVIST))
        tilbakemeldingerRepository.oppdater(fullfort.id, TilbakemeldingOppdaterRequest(fullfort.kategori, null, TilbakemeldingStatus.FULLFORT))

        val (filtrert, filtrertTotalt) = tilbakemeldingerRepository.hentSide(1, visAlle = false)
        assertEquals(1, filtrertTotalt)
        assertEquals(1, filtrert.size)
        assertEquals(ny.id, filtrert[0].id)

        val (alle, alleTotalt) = tilbakemeldingerRepository.hentSide(1, visAlle = true)
        assertEquals(3, alleTotalt)
        assertEquals(3, alle.size)
    }

    @Test
    fun `Skal kunne oppdatere kategori, trelloLenke og status`() {
        val tilbakemelding = Tilbakemelding(
            navn = "Test",
            tilbakemelding = "En tilbakemelding",
            kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF,
        )
        val lagret = tilbakemeldingerRepository.opprett(tilbakemelding)

        val oppdaterRequest = TilbakemeldingOppdaterRequest(
            kategori = TilbakemeldingKategori.STILLINGSOPPDRAG,
            trelloLenke = "https://trello.com/c/abc123",
            status = TilbakemeldingStatus.VURDERING,
        )
        val oppdatert = tilbakemeldingerRepository.oppdater(lagret.id, oppdaterRequest)

        assertEquals(TilbakemeldingKategori.STILLINGSOPPDRAG, oppdatert.kategori)
        assertEquals("https://trello.com/c/abc123", oppdatert.trelloLenke)
        assertEquals(TilbakemeldingStatus.VURDERING, oppdatert.status)
        assertEquals(lagret.tilbakemelding, oppdatert.tilbakemelding)
    }

    @Test
    fun `Skal kunne sette status til AVVIST`() {
        val lagret = tilbakemeldingerRepository.opprett(
            Tilbakemelding(
                navn = "Test",
                tilbakemelding = "Avvis denne",
                kategori = TilbakemeldingKategori.ETTERREGISTRERINGER,
            )
        )

        val oppdatert = tilbakemeldingerRepository.oppdater(
            lagret.id,
            TilbakemeldingOppdaterRequest(
                kategori = lagret.kategori,
                trelloLenke = null,
                status = TilbakemeldingStatus.AVVIST,
            )
        )

        assertEquals(TilbakemeldingStatus.AVVIST, oppdatert.status)
    }

    @Test
    fun `Skal kunne sette status til FULLFORT`() {
        val lagret = tilbakemeldingerRepository.opprett(
            Tilbakemelding(
                navn = "Test",
                tilbakemelding = "Fullfør denne",
                kategori = TilbakemeldingKategori.STILLINGSOPPDRAG,
            )
        )

        val oppdatert = tilbakemeldingerRepository.oppdater(
            lagret.id,
            TilbakemeldingOppdaterRequest(
                kategori = lagret.kategori,
                trelloLenke = null,
                status = TilbakemeldingStatus.FULLFORT,
            )
        )

        assertEquals(TilbakemeldingStatus.FULLFORT, oppdatert.status)
    }

    @Test
    fun `Skal kunne slette en tilbakemelding`() {
        val lagret = tilbakemeldingerRepository.opprett(
            Tilbakemelding(
                navn = "Test",
                tilbakemelding = "Slett denne",
                kategori = TilbakemeldingKategori.REKRUTTERINGSTREFF,
            )
        )

        tilbakemeldingerRepository.slett(lagret.id)

        val (tilbakemeldinger, _) = tilbakemeldingerRepository.hentSide(1)
        assertTrue(tilbakemeldinger.none { it.id == lagret.id })
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid sletter navn for gamle tilbakemeldinger og returnerer antall`() {
        val tilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        val annenTilbakemelding = tilbakemeldingerRepository.opprett(annenTilbakemeldingMedNavn)

        testDatabase.settTilbakemeldingDato(tilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))
        testDatabase.settTilbakemeldingDato(annenTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))

        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(2, antallSlettede)
        assertNull(testDatabase.hentTilbakemelding(tilbakemelding.id).navn)
        assertNull(testDatabase.hentTilbakemelding(annenTilbakemelding.id).navn)
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid returnerer 0 og endrer ingenting dersom ingen tilbakemeldinger er gamle nok`() {
        val tilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        val annenTilbakemelding = tilbakemeldingerRepository.opprett(annenTilbakemeldingMedNavn)

        testDatabase.settTilbakemeldingDato(tilbakemelding.id, LocalDateTime.now())
        testDatabase.settTilbakemeldingDato(annenTilbakemelding.id, LocalDateTime.now())

        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(0, antallSlettede)
        assertEquals(tilbakemeldingMedNavn.navn, testDatabase.hentTilbakemelding(tilbakemelding.id).navn)
        assertEquals(annenTilbakemeldingMedNavn.navn, testDatabase.hentTilbakemelding(annenTilbakemelding.id).navn)
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid beholder øvrige felter`() {
        val tilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        testDatabase.settTilbakemeldingDato(tilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))

        val tilbakemeldingFørSletting = testDatabase.hentTilbakemelding(tilbakemelding.id)

        tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(tilbakemeldingFørSletting.copy(navn = null), testDatabase.hentTilbakemelding(tilbakemelding.id))
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid teller ikke rader der navn allerede er null`() {
        val anonymTilbakemelding = tilbakemeldingerRepository.opprett(anonymTilbakemelding)
        val navngittTilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)

        testDatabase.settTilbakemeldingDato(anonymTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))
        testDatabase.settTilbakemeldingDato(navngittTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))

        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(1, antallSlettede)
        assertNull(testDatabase.hentTilbakemelding(anonymTilbakemelding.id).navn)
        assertNull(testDatabase.hentTilbakemelding(navngittTilbakemelding.id).navn)
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid sletter kun tilbakemeldinger eldre enn angitte måneder`() {
        val gammelTilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        val nyTilbakemelding = tilbakemeldingerRepository.opprett(annenTilbakemeldingMedNavn)

        testDatabase.settTilbakemeldingDato(gammelTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))
        testDatabase.settTilbakemeldingDato(nyTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES - 3))

        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(1, antallSlettede)
        assertNull(testDatabase.hentTilbakemelding(gammelTilbakemelding.id).navn)
        assertEquals(annenTilbakemeldingMedNavn.navn, testDatabase.hentTilbakemelding(nyTilbakemelding.id).navn)
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid sletter kun tilbakemeldinger eldre enn angitte dager`() {
        val gammelTilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        val nyTilbakemelding = tilbakemeldingerRepository.opprett(annenTilbakemeldingMedNavn)

        testDatabase.settTilbakemeldingDato(gammelTilbakemelding.id, LocalDateTime.now().minusDays(10))
        testDatabase.settTilbakemeldingDato(nyTilbakemelding.id, LocalDateTime.now().minusDays(5))

        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(0, 9)

        assertEquals(1, antallSlettede)
        assertNull(testDatabase.hentTilbakemelding(gammelTilbakemelding.id).navn)
        assertEquals(annenTilbakemeldingMedNavn.navn, testDatabase.hentTilbakemelding(nyTilbakemelding.id).navn)
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid kombinerer måneder og dager`() {
        val gammelTilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        val nyTilbakemelding = tilbakemeldingerRepository.opprett(annenTilbakemeldingMedNavn)

        testDatabase.settTilbakemeldingDato(gammelTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(20))
        testDatabase.settTilbakemeldingDato(nyTilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(10))

        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 15)

        assertEquals(1, antallSlettede)
        assertNull(testDatabase.hentTilbakemelding(gammelTilbakemelding.id).navn)
        assertEquals(annenTilbakemeldingMedNavn.navn, testDatabase.hentTilbakemelding(nyTilbakemelding.id).navn)
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid er idempotent`() {
        val tilbakemelding = tilbakemeldingerRepository.opprett(tilbakemeldingMedNavn)
        testDatabase.settTilbakemeldingDato(tilbakemelding.id, LocalDateTime.now().minusMonths(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES).minusDays(1))

        val førsteKjøring = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)
        val etterFørsteKjøring = testDatabase.hentTilbakemelding(tilbakemelding.id)
        val andreKjøring = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(1, førsteKjøring)
        assertEquals(0, andreKjøring)
        assertEquals(etterFørsteKjøring, testDatabase.hentTilbakemelding(tilbakemelding.id))
    }

    @Test
    fun `slettNavnFraTilbakemeldingerEldreEnnAngittTid returnerer 0 når tabellen er tom`() {
        val antallSlettede = tilbakemeldingerRepository.slettNavnFraTilbakemeldingerEldreEnnAngittTid(ANTALL_MÅNEDER_ETTER_TILBAKEMELDING_NAVN_SLETTES, 0)

        assertEquals(0, antallSlettede)
    }
}
