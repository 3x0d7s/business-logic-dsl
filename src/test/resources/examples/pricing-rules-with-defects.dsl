// Travel Agency: voucher pricing policy, FIRST DRAFT written by a business analyst.
// It contains typical mistakes that the static analyzer finds before the rules go live.

context {
    voucherPrice: number,
    tourType: string,
    customerTier: string,      // REGULAR | GOLD | VIP
    ordersCount: number,
    hotDeal: boolean,
    daysBeforeStart: number
}

rule HotTourDiscount priority 100
    description "Hot tours get a fixed 30% discount that is not combined with other discounts"
when #hotDeal and #daysBeforeStart <= 7
then pricing.applyDiscount(30, "HOT_TOUR")
stop

rule VipDiscount priority 50
when #customerTier == "VIP" and #voucherPrice >= 1000
then pricing.applyDiscount(15, "VIP")

rule LoyalCustomerDiscount priority 40
when #ordersCount >= 5 and #customerTier in ["GOLD", "VIP"]
then pricing.applyDiscount(10, "LOYALTY")

// defect 1: can never fire, HotTourDiscount always fires first and stops evaluation
rule LastMinuteDeal priority 10
when #hotDeal == true and #daysBeforeStart < 3
then pricing.applyDiscount(40, "LAST_MINUTE")

// defect 2: contradictory condition (typo: should be "> 1500")
rule FamilyTourBonus
when #tourType == "FAMILY" and #voucherPrice > 2000 and #voucherPrice < 1500
then pricing.addBonus("KIDS_FREE")

rule HighValueOrderFlag
when #voucherPrice >= 1500
then pricing.flagHighValue(#voucherPrice)
