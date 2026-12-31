package io.github.marcbalastegui.busybusiness.core.company;

import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A player's company, registered at an agency (DESIGN.md 3). Its id is also its bank account's owner id. */
public final class Company {
    public enum GrantStatus {
        /** Granted: not paid into the account yet (no account) */
        AWAITING_ACCOUNT,
        /** Paid: the condition is running */
        RUNNING,
        /** Condition met: the grant is the company's */
        KEPT,
        /** Condition not met: a bill to give it back was issued */
        TO_RETURN,
        /** No grant (already had one in this village, or the treasury was empty) */
        NONE
    }

    private final UUID id;
    private final String name;
    private final UUID owner;
    private final int foundedDay;
    private final boolean hasLetter;
    private final Map<String, Licence> licences = new LinkedHashMap<>();
    private final List<Shop> shops = new ArrayList<>();
    private long grant;
    private GrantStatus grantStatus;
    private int grantDay = -1;
    private int openDays;
    private Bill grantReturn;

    Company(UUID id, String name, UUID owner, int foundedDay, boolean hasLetter) {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.foundedDay = foundedDay;
        this.hasLetter = hasLetter;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    /** The player who owns it. */
    public UUID owner() { return owner; }
    public int foundedDay() { return foundedDay; }
    /** Whether the agency gave it a letter of introduction for the bank. */
    public boolean hasLetter() { return hasLetter; }
    public Map<String, Licence> licences() { return Collections.unmodifiableMap(licences); }
    public List<Shop> shops() { return Collections.unmodifiableList(shops); }
    public long grant() { return grant; }
    public GrantStatus grantStatus() { return grantStatus; }
    /** Day the grant was paid into the account, or -1. */
    public int grantDay() { return grantDay; }
    /** Days of the grant's condition on which the company had an open shop. */
    public int openDays() { return openDays; }
    public Bill grantReturn() { return grantReturn; }

    /** Sectors it may sell today: licences not suspended. */
    public Set<String> activeSectors() {
        Set<String> out = new LinkedHashSet<>();
        licences.values().stream().filter(l -> !l.isSuspended()).forEach(l -> out.add(l.sector()));
        return out;
    }

    /** Whether it may buy at the fisheries themselves (Marc, 31 Dec): the fee paid, and up to date. */
    public boolean buysAtFisheries() { return activeSectors().contains(io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.FISHERY); }

    void addLicence(Licence licence) { licences.put(licence.sector(), licence); }
    void addShop(Shop shop) { shops.add(shop); }
    void setGrant(long amount, GrantStatus status) { this.grant = amount; this.grantStatus = status; }
    void setGrantStatus(GrantStatus status) { this.grantStatus = status; }
    void setGrantDay(int day) { this.grantDay = day; }
    void countOpenDay() { openDays++; }
    void setGrantReturn(Bill bill) { this.grantReturn = bill; }
}
