// Travel Agency: voucher pricing policy, FIXED version (passes static analysis and its own tests).

context {
    voucherPrice: number,
    tourType: string,
    customerTier: string,      // REGULAR | GOLD | VIP
    ordersCount: number,
    hotDeal: boolean,
    daysBeforeStart: number
}

rule LastMinuteDeal priority 110
    description "Hot tour starting in less than 3 days: 40%, nothing else applies"
when #hotDeal and #daysBeforeStart < 3
then pricing.applyDiscount(40, "LAST_MINUTE")
stop

rule HotTourDiscount priority 100
    description "Hot tours get a fixed 30% discount that is not combined with other discounts"
when #hotDeal and #daysBeforeStart <= 7
then pricing.applyDiscount(30, "HOT_TOUR")
stop

rule VipDiscount priority 50
when #customerTier == "VIP" and #voucherPrice >= 1000
then pricing.applyDiscount(15, "VIP")

rule LoyalCustomerDiscount priority 40
when #ordersCount >= 5 and #customerTier == "GOLD"
then pricing.applyDiscount(10, "LOYALTY")

rule FamilyTourBonus
when #tourType == "FAMILY" and #voucherPrice > 1500
then pricing.addBonus("KIDS_FREE")

rule HighValueOrderFlag
when #voucherPrice >= 1500
then pricing.flagHighValue(#voucherPrice)

// ---- executable specification: checked on every load, a failing test blocks activation
test VipBigOrder
    given customerTier = "VIP", voucherPrice = 1800, ordersCount = 6, hotDeal = false, daysBeforeStart = 30, tourType = "SAFARI"
    expect VipDiscount, HighValueOrderFlag

test GoldLoyalFamily
    given customerTier = "GOLD", voucherPrice = 2100, ordersCount = 7, hotDeal = false, daysBeforeStart = 40, tourType = "FAMILY"
    expect LoyalCustomerDiscount, FamilyTourBonus, HighValueOrderFlag

test HotTourIsNotCombined
    given customerTier = "VIP", voucherPrice = 1200, ordersCount = 10, hotDeal = true, daysBeforeStart = 5, tourType = "BEACH"
    expect HotTourDiscount

test LastMinuteWins
    given customerTier = "REGULAR", voucherPrice = 900, ordersCount = 0, hotDeal = true, daysBeforeStart = 1, tourType = "BEACH"
    expect LastMinuteDeal

test RegularCustomer
    given customerTier = "REGULAR", voucherPrice = 500, ordersCount = 1, hotDeal = false, daysBeforeStart = 20, tourType = "BEACH"
    expect none
