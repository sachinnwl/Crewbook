package com.example.data.seed

import com.example.data.model.EmploymentStatus
import kotlin.math.roundToLong

enum class VedantRosterGroup(
    val title: String,
    val subtitle: String,
    val memberCount: Int
) {
    ACTIVE_PF_ESIC(
        title = "Active Crew (PF + ESIC + Rates Matched)",
        subtitle = "37 active across 7 depts — P Rate & OT Rate verified",
        memberCount = 37
    ),
    LEFT_SERVICE(
        title = "ESIC Left Service (0 Days)",
        subtitle = "23 former members marked Inactive",
        memberCount = 23
    )
}

data class VedantRosterEntry(
    val fullName: String,
    val uanNumber: String,
    val esiNumber: String,
    val status: EmploymentStatus,
    val pfGrossNov26: Double,
    val group: VedantRosterGroup,
    val department: String = "",
    val dailyRate: Double = 0.0,
    val otDayRate: Double = 0.0,
    val notes: String = ""
) {
    val stableKey: String
        get() = when {
            uanNumber.isNotBlank() -> "UAN:$uanNumber"
            esiNumber.isNotBlank() -> "ESI:$esiNumber"
            else -> "NAME:$fullName"
        }

    val otHourlyRate: Double
        get() = if (otDayRate > 0.0) ((otDayRate / 8.0) * 100.0).roundToLong() / 100.0 else 0.0

    val pfApplicable: Boolean get() = uanNumber.isNotBlank()
    val esicApplicable: Boolean get() = esiNumber.isNotBlank()
}

/**
 * Verified, deduplicated Vedant Engineering Services Nov 2026 roster reconciled across:
 * - EPFO PF ECR (KDNSK3256369000): 37 members, EPF ₹57,327, EPS ₹39,065, EPF-EPS ₹18,262
 * - ESIC Contribution History (36000207010000999): 60 members, Wages ₹8,07,397.60, IP ₹6,072.00
 * - Vedant Rate Sheet (Nov 2026): 37 workers, Gross ₹7,89,697, Adv ₹26,000, PF ₹57,326, ESIC ₹6,055, PTRC ₹6,775
 *
 * Total: 60 unique employees (37 UANs, 60 ESIC IPs, 37 rated with P & OT rates, 23 Left Service, 0 duplicates).
 */
object VedantVerifiedRoster {
    const val PERIOD_LABEL = "Nov 2026"
    const val PF_EST_ID = "KDNSK3256369000"
    const val ESIC_CODE = "36000207010000999"

    val entries: List<VedantRosterEntry> = listOf(
        // --- SM4 Maintenance (9) ---
        VedantRosterEntry(
            fullName = "PRASHANT JANARDHAN SHARDUL",
            uanNumber = "101352540242",
            esiNumber = "3600835190",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 31313.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 550.0,
            otDayRate = 550.0,
            notes = "PF name: PRASHANT JANARDHAN"
        ),
        VedantRosterEntry(
            fullName = "BHOLA RAM YADAV",
            uanNumber = "101251478047",
            esiNumber = "3601230795",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 6161.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 600.0,
            otDayRate = 600.0
        ),
        VedantRosterEntry(
            fullName = "MANGESH MEDHANE",
            uanNumber = "100217988313",
            esiNumber = "3600388032",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 23556.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 609.0,
            otDayRate = 609.0,
            notes = "PF Repo: MANGESH LAHANU MEDHNE"
        ),
        VedantRosterEntry(
            fullName = "NAVNATH BALU VAYKANDE",
            uanNumber = "101810279346",
            esiNumber = "3601092926",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 27126.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 529.13,
            otDayRate = 412.84
        ),
        VedantRosterEntry(
            fullName = "YOGESH RAUT",
            uanNumber = "100455495541",
            esiNumber = "3600388000",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21463.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 741.36,
            otDayRate = 825.68,
            notes = "PF Repo: YOGESH GOPAL"
        ),
        VedantRosterEntry(
            fullName = "RUPESH VILAS RAJGURU",
            uanNumber = "101728340727",
            esiNumber = "3601366484",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 22191.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 456.67,
            otDayRate = 405.15
        ),
        VedantRosterEntry(
            fullName = "GANESH KUMAR YADAV",
            uanNumber = "101035723865",
            esiNumber = "3516364960",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 3201.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 709.0,
            otDayRate = 709.0,
            notes = "PF name: GANESH KUMAR"
        ),
        VedantRosterEntry(
            fullName = "CHAVAN SOMNATH BHIKA",
            uanNumber = "101119452416",
            esiNumber = "3601072075",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 32832.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 550.0,
            otDayRate = 550.0
        ),
        VedantRosterEntry(
            fullName = "NARESH YADAV",
            uanNumber = "101257277292",
            esiNumber = "3307885090",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 2792.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Maintenance",
            dailyRate = 550.0,
            otDayRate = 550.0
        ),

        // --- SM2 Production (1) ---
        VedantRosterEntry(
            fullName = "BALU BHANGRE",
            uanNumber = "101119452485",
            esiNumber = "3600350797",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21268.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM2 Production",
            dailyRate = 529.13,
            otDayRate = 412.84,
            notes = "PF Repo: BALU MURLIDHAR BHANGRE"
        ),

        // --- SM4 Production (11) ---
        VedantRosterEntry(
            fullName = "PANDIT GAIKWAD",
            uanNumber = "100038664841",
            esiNumber = "3600388025",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 22062.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0,
            notes = "PF Repo: PANDIT NATHU GAIKWAD"
        ),
        VedantRosterEntry(
            fullName = "GANESH WABALE",
            uanNumber = "100862111910",
            esiNumber = "3600390326",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 27015.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0,
            notes = "PF Repo: GANESH KAILAS WABALE"
        ),
        VedantRosterEntry(
            fullName = "TARKESHWAR SAH",
            uanNumber = "102404807895",
            esiNumber = "3601936838",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 12416.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 529.13,
            otDayRate = 412.84
        ),
        VedantRosterEntry(
            fullName = "NANA JADHAV",
            uanNumber = "100886872260",
            esiNumber = "3600388027",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 20842.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0,
            notes = "PF Repo: NANA HIRAMAN JADHAV"
        ),
        VedantRosterEntry(
            fullName = "SOMANATH CHANDRABHAN DESHAMUKH",
            uanNumber = "101120032948",
            esiNumber = "3600432487",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 28122.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0,
            notes = "PF return: Somanath Chandrabhan Deshmukh"
        ),
        VedantRosterEntry(
            fullName = "GOVINDA SAH",
            uanNumber = "100021211018",
            esiNumber = "3600387877",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 20636.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 529.13,
            otDayRate = 412.84
        ),
        VedantRosterEntry(
            fullName = "UPENDRA SINGH",
            uanNumber = "101014433633",
            esiNumber = "3600346283",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21304.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 529.13,
            otDayRate = 412.84,
            notes = "PF Repo: UPENDRASINGH RADHESHYAM SINGH"
        ),
        VedantRosterEntry(
            fullName = "PRAVINKUMAR AHER",
            uanNumber = "101377217978",
            esiNumber = "3601242682",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 26404.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0,
            notes = "PF Repo: PRAVINKUMAR KACHARU AHER"
        ),
        VedantRosterEntry(
            fullName = "PRAKASH VASANT SHINDE",
            uanNumber = "101120032995",
            esiNumber = "3601527022",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 24098.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0
        ),
        VedantRosterEntry(
            fullName = "JIVAN KISHOR PATIL",
            uanNumber = "101583766905",
            esiNumber = "3601371147",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 24712.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0
        ),
        VedantRosterEntry(
            fullName = "CHANDRAKANT BABN ZURADE",
            uanNumber = "102381929775",
            esiNumber = "3601936822",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 29129.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 Production",
            dailyRate = 597.87,
            otDayRate = 818.0,
            notes = "PF return: Chandrakant Zurde"
        ),

        // --- SM2/A Maintenance (3) ---
        VedantRosterEntry(
            fullName = "SANTOSH KUMAR PAL",
            uanNumber = "101438909609",
            esiNumber = "3308316259",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 35082.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM2/A Maintenance",
            dailyRate = 607.11,
            otDayRate = 607.11,
            notes = "PF Repo: SANTOSH PAL"
        ),
        VedantRosterEntry(
            fullName = "SAURABH KUMAR BARMAN",
            uanNumber = "101457623142",
            esiNumber = "3600887605",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 9023.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM2/A Maintenance",
            dailyRate = 657.11,
            otDayRate = 657.11
        ),
        VedantRosterEntry(
            fullName = "VIVEK KUMAR",
            uanNumber = "101314787000",
            esiNumber = "3601318636",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 11213.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM2/A Maintenance",
            dailyRate = 607.11,
            otDayRate = 607.11,
            notes = "Same ESIC IP also listed under Utility Everest (0 days / Suspension)"
        ),

        // --- SM4 High Skilled Operators (8) ---
        VedantRosterEntry(
            fullName = "SWAPNIL DINKARRAO YADAV",
            uanNumber = "100472345774",
            esiNumber = "3600336877",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 26963.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 694.53,
            otDayRate = 818.0,
            notes = "PF Repo: SWAPNIL DINKARRAO YADAO"
        ),
        VedantRosterEntry(
            fullName = "ASHOK NAMDEVRAO SHINDE",
            uanNumber = "100472798317",
            esiNumber = "3600336871",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 27295.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 694.53,
            otDayRate = 818.0,
            notes = "PF Repo: ASHOK NAMDEVRAV SHINDE"
        ),
        VedantRosterEntry(
            fullName = "BHASKAR MOTIRAM MAHULE",
            uanNumber = "100472751536",
            esiNumber = "3600336872",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 23128.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 694.53,
            otDayRate = 818.0,
            notes = "PF return: BHASKAR MAHULE"
        ),
        VedantRosterEntry(
            fullName = "CHANDRABHAN SANTU GAUD",
            uanNumber = "100473105234",
            esiNumber = "3600336875",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 30979.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 698.75,
            otDayRate = 803.76,
            notes = "PF Repo: CHANDRABHAN SANTU GOUD"
        ),
        VedantRosterEntry(
            fullName = "PANDURANG VASANT POWAR",
            uanNumber = "100473322647",
            esiNumber = "3600336878",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 24750.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 696.64,
            otDayRate = 803.76,
            notes = "PF return: PANDURANG PAWAR"
        ),
        VedantRosterEntry(
            fullName = "RAMESHWAR MADHUKARRAO KHANDAGALE",
            uanNumber = "100472665177",
            esiNumber = "3600336876",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21721.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 694.53,
            otDayRate = 818.0,
            notes = "PF Repo: RAMESHWAR MADHAVRAO KHANDAGALE"
        ),
        VedantRosterEntry(
            fullName = "UDDHAV SHRIRAM BURDE",
            uanNumber = "100473189684",
            esiNumber = "3600336874",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 29795.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 694.53,
            otDayRate = 818.0,
            notes = "PF Repo: UDHDAV SHRIRAM BORUDE"
        ),
        VedantRosterEntry(
            fullName = "VINAYAK MOTIRAM BONDRE",
            uanNumber = "100472751618",
            esiNumber = "3600336873",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 12914.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM4 High Skilled Operators",
            dailyRate = 694.53,
            otDayRate = 818.0,
            notes = "EPS=0 in Nov 2026 PF ECR; Repo: BONDARE"
        ),

        // --- Electricians (3) ---
        VedantRosterEntry(
            fullName = "LALESH PUNDLIK SONAWANE",
            uanNumber = "101030437741",
            esiNumber = "3600388454",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 23143.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "Electricians",
            dailyRate = 616.32,
            otDayRate = 489.38,
            notes = "PF return: LALESH SONAWANE"
        ),
        VedantRosterEntry(
            fullName = "GOPAL NIRUTTI PITHE",
            uanNumber = "101030437773",
            esiNumber = "3600388456",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 21144.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "Electricians",
            dailyRate = 616.32,
            otDayRate = 489.38,
            notes = "PF Repo: GOPAL NIVRUTTI PITHE"
        ),
        VedantRosterEntry(
            fullName = "FAKIRA NANDU PAGE",
            uanNumber = "101115569286",
            esiNumber = "3600388457",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 18833.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "Electricians",
            dailyRate = 616.32,
            otDayRate = 489.38,
            notes = "PF return: FAKIRA PAGE"
        ),

        // --- SM3 Maintenance (2) ---
        VedantRosterEntry(
            fullName = "JOHNI SANGMA",
            uanNumber = "101893974023",
            esiNumber = "3601687043",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 32423.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM3 Maintenance",
            dailyRate = 686.82,
            otDayRate = 686.82
        ),
        VedantRosterEntry(
            fullName = "LUK SANGMA",
            uanNumber = "101262381330",
            esiNumber = "7343438378",
            status = EmploymentStatus.ACTIVE,
            pfGrossNov26 = 31684.0,
            group = VedantRosterGroup.ACTIVE_PF_ESIC,
            department = "SM3 Maintenance",
            dailyRate = 686.82,
            otDayRate = 686.82
        ),

        // --- ESIC Left Service / 0 Days (23 members) ---
        VedantRosterEntry(
            fullName = "RAJARAM PAL",
            uanNumber = "",
            esiNumber = "3313222587",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "ABHISHEK BARMAN",
            uanNumber = "",
            esiNumber = "3317974367",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "PANDURANG RAMHARI SHINDE",
            uanNumber = "",
            esiNumber = "3600336881",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "SHYAM RAJBHAR",
            uanNumber = "",
            esiNumber = "3600388023",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "HARISHANKAR TIWARI",
            uanNumber = "",
            esiNumber = "3600390347",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "VASANT PANDURANG GANGODE",
            uanNumber = "",
            esiNumber = "3600432298",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "VISHVAS KHAIRNAR",
            uanNumber = "",
            esiNumber = "3600652202",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "NAMADEV MURLIDHAR MAHALE",
            uanNumber = "",
            esiNumber = "3600766483",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "AJAY DHIMAR",
            uanNumber = "",
            esiNumber = "3600887615",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "ANIL SONAWANE",
            uanNumber = "",
            esiNumber = "3600916287",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "RANAJEET SINGH GOND",
            uanNumber = "",
            esiNumber = "3601136717",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service (also in Utility Everest 0 days)"
        ),
        VedantRosterEntry(
            fullName = "CHANDRAKANT MADHAV MORE",
            uanNumber = "",
            esiNumber = "3601218753",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "SANDEEP KUMAR BARMAN",
            uanNumber = "",
            esiNumber = "3601292420",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "RAVINDRA VISHNU PAGARE",
            uanNumber = "",
            esiNumber = "3601371672",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "RAKESH SOMNATH CHAVHAN",
            uanNumber = "",
            esiNumber = "3601634163",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "TAJ VABU",
            uanNumber = "",
            esiNumber = "3601638370",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "SHIVJI SINGH",
            uanNumber = "",
            esiNumber = "3601642874",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "RANJEET KUMAR",
            uanNumber = "",
            esiNumber = "3601654449",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "BHAGWAN SINGH",
            uanNumber = "",
            esiNumber = "3601657661",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "KRISHAN KANT TRIPATHI",
            uanNumber = "",
            esiNumber = "3601674903",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service (also in Utility Birlanu Left Service)"
        ),
        VedantRosterEntry(
            fullName = "ARUN KUMAR",
            uanNumber = "",
            esiNumber = "3601741664",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service (also in Utility Birlanu Left Service)"
        ),
        VedantRosterEntry(
            fullName = "MANOJ BARMAN",
            uanNumber = "",
            esiNumber = "3601783772",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        ),
        VedantRosterEntry(
            fullName = "OMKAR BHARAT MORE",
            uanNumber = "",
            esiNumber = "3601810108",
            status = EmploymentStatus.INACTIVE,
            pfGrossNov26 = 0.0,
            group = VedantRosterGroup.LEFT_SERVICE,
            notes = "ESIC Nov 2026: Left Service"
        )
    )

    val uniqueUanCount: Int = entries.count { it.uanNumber.isNotBlank() }
    val uniqueEsiCount: Int = entries.count { it.esiNumber.isNotBlank() }
    val ratedCount: Int = entries.count { it.dailyRate > 0.0 }
    val activeCount: Int = entries.count { it.status == EmploymentStatus.ACTIVE }
    val inactiveCount: Int = entries.count { it.status == EmploymentStatus.INACTIVE }
}
