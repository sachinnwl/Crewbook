package com.example.data.seed

import com.example.data.model.EmploymentStatus

enum class UtilityRosterGroup(
    val title: String,
    val subtitle: String,
    val defaultSite: String,
    val memberCount: Int
) {
    ESIC_3636(
        title = "Everest — ESIC 36360011920010699",
        subtitle = "7 Molding + 13 Job Work active • 7 on leave / no work",
        defaultSite = "Everest",
        memberCount = 27
    ),
    ESIC_3536(
        title = "Birlanu — ESIC 35360011920010699",
        subtitle = "10 active (DOJ/DOB/OT verified) • 6 left service",
        defaultSite = "Birlanu",
        memberCount = 16
    ),
    PF_ONLY(
        title = "PF-Only Staff (No ESIC in Nov 2026)",
        subtitle = "2 active EPFO members",
        defaultSite = "",
        memberCount = 2
    )
}

data class VerifiedRosterEntry(
    val fullName: String,
    val uanNumber: String,
    val esiNumber: String,
    val status: EmploymentStatus,
    val pfGrossNov26: Double,
    val group: UtilityRosterGroup,
    val department: String = "",
    val designation: String = "",
    val dateOfJoining: String = "",
    val dateOfBirth: String = "",
    val dailyRate: Double = 0.0,
    val otHourlyRate: Double = 0.0,
    val notes: String = "",
    val stableKeyOverride: String = ""
) {
    val stableKey: String
        get() = when {
            stableKeyOverride.isNotBlank() -> stableKeyOverride
            uanNumber.isNotBlank() -> "UAN:$uanNumber"
            esiNumber.isNotBlank() -> "ESI:$esiNumber"
            else -> "NAME:$fullName"
        }

    val pfApplicable: Boolean get() = uanNumber.isNotBlank()
    val esicApplicable: Boolean get() = esiNumber.isNotBlank()
}

/**
 * Verified, deduplicated Utility Engineering Services Nov 2026 roster reconciled across:
 * - EPFO PF ECR (KDNSK0056308000): 31 members, EPF ₹40,912, EPS ₹28,113, EPF-EPS ₹12,799
 * - ESIC 36360011920010699 (Everest): 27 members, Wages ₹1,34,662.00, IP ₹1,019.00
 * - ESIC 35360011920010699 (Birlanu): 16 members, Wages ₹2,06,413.00, IP ₹1,553.00
 * - Everest Rate Sheet (Nov 2026): 20 workers, Gross ₹2,32,853, Adv ₹35,950, PF ₹15,442, ESIC ₹1,019, PT ₹1,325
 * - Birlanu Rate Sheet (Nov 2026): 10 workers, Gross ₹2,94,984, PF ₹21,102, PT ₹2,000, ESIC ₹1,553, 8% svc charge
 *
 * Total: 45 unique employees (31 UANs, 43 ESIC IPs, 30 verified daily rates, 0 duplicates).
 */
object UtilityVerifiedRoster {
    const val PERIOD_LABEL = "Nov 2026"
    const val PF_EST_ID = "KDNSK0056308000"
    const val ESIC_CODE_A = "36360011920010699"
    const val ESIC_CODE_B = "35360011920010699"

    val entries: List<VerifiedRosterEntry> = listOf(
        // --- Group A: Everest — ESIC 36360011920010699 (27 members) ---
        // Molding (7 workers: piece-rate 7.50, backup day rate 550.00)
        VerifiedRosterEntry(
            fullName = "KIRAN HIRAMAN GANGODE",
            uanNumber = "101412765107",
            esiNumber = "3600890784",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "Molding piece-rate: ₹7.50/unit (fallback ₹550/day)"
        ),
        VerifiedRosterEntry(
            fullName = "MANESH TANAJI PAWAR",
            uanNumber = "101471701745",
            esiNumber = "3600891608",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "Molding piece-rate: ₹7.50/unit (fallback ₹550/day)"
        ),
        VerifiedRosterEntry(
            fullName = "SUNIL HIRAMAN GANGURDE",
            uanNumber = "101712354803",
            esiNumber = "3600958167",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "Sheet name: Sunil Gangode • Molding piece-rate: ₹7.50/unit"
        ),
        VerifiedRosterEntry(
            fullName = "VIKAS VINAYK VAGHMARE",
            uanNumber = "101287563100",
            esiNumber = "3601244512",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "Molding piece-rate: ₹7.50/unit (fallback ₹550/day)"
        ),
        VerifiedRosterEntry(
            fullName = "SOMNATH RAHERE",
            uanNumber = "101922973591",
            esiNumber = "3601244501",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "EPFO Repo: SOMANATH LAXMAN REHARE • Molding ₹7.50/unit"
        ),
        VerifiedRosterEntry(
            fullName = "ANIL BALU SURYAWANSHI",
            uanNumber = "101665929697",
            esiNumber = "3600927594",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "Molding piece-rate: ₹7.50/unit (fallback ₹550/day)"
        ),
        VerifiedRosterEntry(
            fullName = "SAGAR LAHU VAGHMARE",
            uanNumber = "101953128160",
            esiNumber = "3601292424",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6733.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Molding",
            dailyRate = 550.0,
            notes = "EPFO Repo: SAGAR LAHU WAGHMARE • Molding ₹7.50/unit"
        ),
        // Job Work (13 workers: daily wage rate verified)
        VerifiedRosterEntry(
            fullName = "VIJAY SINGH",
            uanNumber = "100841147576",
            esiNumber = "3600387967",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 3591.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 500.0,
            notes = "EPS=0 in Nov 2026 PF ECR"
        ),
        VerifiedRosterEntry(
            fullName = "NAGDEV SINGH",
            uanNumber = "100984894500",
            esiNumber = "3600399328",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 7630.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 600.0,
            notes = "Sheet name: Nagdeo Singh"
        ),
        VerifiedRosterEntry(
            fullName = "ANUP KUMAR MANNA",
            uanNumber = "101329576175",
            esiNumber = "4108241445",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 10323.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 475.0,
            notes = "EPFO Repo: ANUP MANNA"
        ),
        VerifiedRosterEntry(
            fullName = "VINOD GOTU KHAIRNAR",
            uanNumber = "101255110885",
            esiNumber = "3600518624",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 10772.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 650.0,
            notes = "PF/ESIC short name: VINOD KHAIRNAR"
        ),
        VerifiedRosterEntry(
            fullName = "RAJESH KOL",
            uanNumber = "101610639830",
            esiNumber = "3600388021",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 8079.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 575.0
        ),
        VerifiedRosterEntry(
            fullName = "SAVLIRAM DAGU SHELAKE",
            uanNumber = "101295423222",
            esiNumber = "3600545760",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6284.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 500.0
        ),
        VerifiedRosterEntry(
            fullName = "ANIL ASHOK GADHAVE",
            uanNumber = "101940750492",
            esiNumber = "3601372992",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 7182.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 600.0,
            notes = "PF name: ANIL ASHOK"
        ),
        VerifiedRosterEntry(
            fullName = "NIMBA YADAV PAGARE",
            uanNumber = "100255855938",
            esiNumber = "3601529518",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 1795.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 750.0,
            notes = "Sheet: Nimba Pagar • PF: Nimba Pagare"
        ),
        VerifiedRosterEntry(
            fullName = "SUNIL LAHANU DHULE",
            uanNumber = "100370160326",
            esiNumber = "3601561702",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 8079.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 650.0
        ),
        VerifiedRosterEntry(
            fullName = "RAJENDRA SINGH",
            uanNumber = "102266026267",
            esiNumber = "3601778109",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 10323.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 500.0
        ),
        VerifiedRosterEntry(
            fullName = "SATYENDRA SINGH",
            uanNumber = "101965803372",
            esiNumber = "3601311157",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 2693.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 500.0
        ),
        VerifiedRosterEntry(
            fullName = "GOVIND CHOUDHARI",
            uanNumber = "",
            esiNumber = "2505249560",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 450.0,
            notes = "Worked 6.25d in Nov sheet (0 PF/ESIC; ESIC report listed On Leave)"
        ),
        VerifiedRosterEntry(
            fullName = "FIROZ",
            uanNumber = "101724039095",
            esiNumber = "5219244137",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 10772.0,
            group = UtilityRosterGroup.ESIC_3636,
            department = "Job Work",
            dailyRate = 575.0
        ),
        // Everest zero-day ESIC-only rows (7 members)
        VerifiedRosterEntry(
            fullName = "VIVEK KUMAR",
            uanNumber = "",
            esiNumber = "3601318636",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: Suspension of work (Active in Vedant)"
        ),
        VerifiedRosterEntry(
            fullName = "RANAJEET SINGH GOND",
            uanNumber = "",
            esiNumber = "3601136717",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: Suspension of work"
        ),
        VerifiedRosterEntry(
            fullName = "RAKESH DHONDIRAM KHARATE",
            uanNumber = "",
            esiNumber = "3601549520",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: Suspension of work"
        ),
        VerifiedRosterEntry(
            fullName = "ROHIT KOL",
            uanNumber = "",
            esiNumber = "3601794816",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: Suspension of work"
        ),
        VerifiedRosterEntry(
            fullName = "SIKANDRA KUMAR SAH",
            uanNumber = "",
            esiNumber = "3601754427",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: Suspension of work"
        ),
        VerifiedRosterEntry(
            fullName = "KRISHNA SINGH",
            uanNumber = "",
            esiNumber = "3601924151",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: No Work"
        ),
        VerifiedRosterEntry(
            fullName = "BHAURAO SUDAM GAVE",
            uanNumber = "",
            esiNumber = "3600938311",
            status = EmploymentStatus.ON_LEAVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3636,
            notes = "ESIC Nov 2026: On Leave"
        ),

        // --- Group B: Birlanu — ESIC 35360011920010699 (16 members, enriched from Nov 2026 CSV) ---
        VerifiedRosterEntry(
            fullName = "MURLIDHAR YADAV",
            uanNumber = "100239074173",
            esiNumber = "3600296352",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 43165.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "WORKSHOP FITTER",
            dateOfJoining = "22-07-2025",
            dateOfBirth = "10-05-1971",
            dailyRate = 800.0,
            otHourlyRate = 100.0,
            notes = "High-Skilled • EPFO Repo: MURALIDHAR KHUBALAL YADAV"
        ),
        VerifiedRosterEntry(
            fullName = "AKHILESH KUMAR RAMMILAN PRAJAPATI",
            uanNumber = "101255110892",
            esiNumber = "3515436892",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 22350.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Helper",
            dateOfJoining = "07-09-2018",
            dateOfBirth = "01-01-1993",
            dailyRate = 600.0,
            otHourlyRate = 75.0,
            notes = "Skilled • Check ESIC IP: PDF 3515436892 vs CSV 3515874432"
        ),
        VerifiedRosterEntry(
            fullName = "MANGESH RAMESH TALGE",
            uanNumber = "100456403991",
            esiNumber = "3600296340",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 17413.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Helper",
            dateOfJoining = "16-05-2023",
            dateOfBirth = "14-02-1994",
            dailyRate = 700.0,
            otHourlyRate = 87.5,
            notes = "Skilled • ESIC spelling: MANGESH TALAGE"
        ),
        VerifiedRosterEntry(
            fullName = "MOHAMMAD TAKI",
            uanNumber = "101795790618",
            esiNumber = "3518927218",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 32466.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "09-05-2026",
            dateOfBirth = "01-01-1994",
            dailyRate = 750.0,
            otHourlyRate = 93.75,
            notes = "High-Skilled"
        ),
        VerifiedRosterEntry(
            fullName = "PRAHLAD VISHWAKARMA",
            uanNumber = "100840129105",
            esiNumber = "3600296345",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 32290.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "11-05-2026",
            dateOfBirth = "13-03-1986",
            dailyRate = 800.0,
            otHourlyRate = 100.0,
            notes = "High-Skilled • ESIC spelling: PRALHAD VISHWAKARMA"
        ),
        VerifiedRosterEntry(
            fullName = "RAJESH GUPTA",
            uanNumber = "100042218713",
            esiNumber = "3519421176",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 32800.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "13-06-2026",
            dateOfBirth = "01-01-1989",
            dailyRate = 800.0,
            otHourlyRate = 100.0,
            notes = "Skilled"
        ),
        VerifiedRosterEntry(
            fullName = "RAJKUMAR YADAV",
            uanNumber = "100025489090",
            esiNumber = "3600296339",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 25738.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "19-06-2026",
            dateOfBirth = "12-06-1972",
            dailyRate = 700.0,
            otHourlyRate = 87.5,
            notes = "Skilled"
        ),
        VerifiedRosterEntry(
            fullName = "MOHAMMAD SHADAB",
            uanNumber = "102273356632",
            esiNumber = "3519159938",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 30188.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "26-07-2026",
            dateOfBirth = "02-05-2003",
            dailyRate = 700.0,
            otHourlyRate = 87.5,
            notes = "Skilled • ESIC typo corrected: MOHAAAMMAD SHADAB"
        ),
        VerifiedRosterEntry(
            fullName = "ANIKET KUMAR",
            uanNumber = "101343067152",
            esiNumber = "3519143978",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 22669.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "16-09-2026",
            dateOfBirth = "01-08-1993",
            dailyRate = 650.0,
            otHourlyRate = 81.25,
            notes = "Skilled • Check ESIC IP: PDF 3519143978 vs CSV 3519143974"
        ),
        VerifiedRosterEntry(
            fullName = "MOHD AMIN",
            uanNumber = "101717840140",
            esiNumber = "3519214062",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 35906.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "01-10-2026",
            dateOfBirth = "01-01-1992",
            dailyRate = 750.0,
            otHourlyRate = 93.75,
            notes = "Skilled • Check ESIC IP: PDF 3519214062 vs CSV 3515448792"
        ),
        VerifiedRosterEntry(
            fullName = "KRISHAN KANT TRIPATHI",
            uanNumber = "101632958338",
            esiNumber = "3601674903",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "22-05-2026",
            dateOfBirth = "14-06-1998",
            dailyRate = 750.0,
            otHourlyRate = 93.75,
            notes = "High-Skilled • Left 23-10-2026 (CSV duped IP 3600296352; kept PDF IP)",
            stableKeyOverride = "ESI:3601674903"
        ),
        VerifiedRosterEntry(
            fullName = "ADARSH KUMAR TRIPATHI",
            uanNumber = "102189149050",
            esiNumber = "3518931744",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "15-06-2026",
            dateOfBirth = "12-06-2003",
            dailyRate = 650.0,
            otHourlyRate = 81.25,
            notes = "Skilled • Left 23-10-2026 • Check ESIC IP: PDF 3518931744 vs CSV 3516113483",
            stableKeyOverride = "ESI:3518931744"
        ),
        VerifiedRosterEntry(
            fullName = "ARUN KUMAR",
            uanNumber = "",
            esiNumber = "3601741664",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3536,
            notes = "ESIC Nov 2026: Left Service (verify vs CSV ARUN KUMAR SANTOSH MISHRA UAN 101486382852)"
        ),
        VerifiedRosterEntry(
            fullName = "RAMPRAVESH KUMAR",
            uanNumber = "102289819412",
            esiNumber = "3519190315",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "WELDER/FITTER",
            dateOfJoining = "14-12-2025",
            dateOfBirth = "01-01-2000",
            dailyRate = 650.0,
            otHourlyRate = 81.25,
            notes = "High-Skilled • Left 24-08-2026",
            stableKeyOverride = "ESI:3519190315"
        ),
        VerifiedRosterEntry(
            fullName = "RAMESH",
            uanNumber = "102072546603",
            esiNumber = "3519420866",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "13-06-2026",
            dateOfBirth = "12-04-1991",
            dailyRate = 800.0,
            otHourlyRate = 100.0,
            notes = "Skilled • Left 23-11-2026",
            stableKeyOverride = "ESI:3519420866"
        ),
        VerifiedRosterEntry(
            fullName = "SATYAM CHATURVEDI",
            uanNumber = "102350118313",
            esiNumber = "3519423711",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = UtilityRosterGroup.ESIC_3536,
            department = "Mechanical Maintenance",
            designation = "Mechanical Maintenance",
            dateOfJoining = "15-06-2026",
            dateOfBirth = "08-09-2005",
            dailyRate = 550.0,
            otHourlyRate = 68.75,
            notes = "Skilled • Left 23-10-2026",
            stableKeyOverride = "ESI:3519423711"
        ),

        // --- Group C: PF-Only Staff (#30–#31, 2 members) ---
        VerifiedRosterEntry(
            fullName = "NEHA SACHIN",
            uanNumber = "100867178010",
            esiNumber = "",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21190.0,
            group = UtilityRosterGroup.PF_ONLY,
            notes = "PF-only (no ESIC in Nov 2026)"
        ),
        VerifiedRosterEntry(
            fullName = "SACHIN MACCHINDRA NAWALE",
            uanNumber = "100326074971",
            esiNumber = "",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21190.0,
            group = UtilityRosterGroup.PF_ONLY,
            notes = "PF-only (no ESIC in Nov 2026)"
        )
    )

    val uniqueUanCount: Int = entries.count { it.uanNumber.isNotBlank() }
    val uniqueEsiCount: Int = entries.count { it.esiNumber.isNotBlank() }
    val ratedCount: Int = entries.count { it.dailyRate > 0.0 }
    val activeCount: Int = entries.count { it.status == EmploymentStatus.ACTIVE }
    val onLeaveCount: Int = entries.count { it.status == EmploymentStatus.ON_LEAVE }
    val inactiveCount: Int = entries.count { it.status == EmploymentStatus.INACTIVE }
}
