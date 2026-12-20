package com.zee.subtrack.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "people")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "subscriptions")
data class Subscription(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val billingDay: Int = 20,
    val currency: String = "NGN",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "memberships",
    indices = [Index("personId"), Index("subscriptionId"), Index(value = ["personId", "subscriptionId"], unique = true)]
)
data class Membership(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val subscriptionId: Long,
    val nextDueDate: Long = 0L,
    val lastAmount: Long = 0L,
    val active: Boolean = true
)

@Entity(tableName = "payments", indices = [Index("membershipId")])
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val membershipId: Long,
    val amount: Long,
    val months: Int,
    val paidAt: Long,
    val coverageStart: Long,
    val coverageEnd: Long,
    val note: String = ""
)

data class MembershipView(
    @Embedded val membership: Membership,
    val personName: String,
    val subscriptionName: String,
    val currency: String
)

@Dao
interface SubTrackDao {
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE") fun people(): Flow<List<Person>>
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") fun subscriptions(): Flow<List<Subscription>>
    @Query("SELECT memberships.*, people.name AS personName, subscriptions.name AS subscriptionName, subscriptions.currency AS currency FROM memberships JOIN people ON people.id=memberships.personId JOIN subscriptions ON subscriptions.id=memberships.subscriptionId ORDER BY subscriptions.name, people.name")
    fun membershipViews(): Flow<List<MembershipView>>
    @Query("SELECT * FROM payments ORDER BY paidAt DESC") fun payments(): Flow<List<Payment>>
    @Query("SELECT * FROM memberships") suspend fun allMemberships(): List<Membership>
    @Query("SELECT * FROM people") suspend fun allPeople(): List<Person>
    @Query("SELECT * FROM subscriptions") suspend fun allSubscriptions(): List<Subscription>
    @Query("SELECT * FROM payments") suspend fun allPayments(): List<Payment>
    @Query("DELETE FROM payments") suspend fun clearPayments()
    @Query("DELETE FROM memberships") suspend fun clearMemberships()
    @Query("DELETE FROM subscriptions") suspend fun clearSubscriptions()
    @Query("DELETE FROM people") suspend fun clearPeople()
    @Insert suspend fun insertPeople(items: List<Person>)
    @Insert suspend fun insertSubscriptions(items: List<Subscription>)
    @Insert suspend fun insertMemberships(items: List<Membership>)
    @Insert suspend fun insertPayments(items: List<Payment>)
    @Query("SELECT * FROM memberships WHERE personId=:personId AND subscriptionId=:subscriptionId LIMIT 1") suspend fun membershipFor(personId: Long, subscriptionId: Long): Membership?
    @Query("SELECT memberships.*, people.name AS personName, subscriptions.name AS subscriptionName, subscriptions.currency AS currency FROM memberships JOIN people ON people.id=memberships.personId JOIN subscriptions ON subscriptions.id=memberships.subscriptionId WHERE memberships.id=:id LIMIT 1") suspend fun membershipView(id: Long): MembershipView?
    @Insert suspend fun insertPerson(person: Person): Long
    @Insert suspend fun insertSubscription(subscription: Subscription): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMembership(membership: Membership): Long
    @Update suspend fun updateMembership(membership: Membership)
    @Insert suspend fun insertPayment(payment: Payment): Long
    @Query("SELECT * FROM people WHERE id=:id") suspend fun person(id: Long): Person?
    @Query("SELECT * FROM subscriptions WHERE id=:id") suspend fun subscription(id: Long): Subscription?
}

@Database(entities = [Person::class, Subscription::class, Membership::class, Payment::class], version = 1, exportSchema = true)
abstract class SubTrackDatabase : RoomDatabase() {
    abstract fun dao(): SubTrackDao
    companion object {
        @Volatile private var INSTANCE: SubTrackDatabase? = null
        fun get(context: android.content.Context): SubTrackDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, SubTrackDatabase::class.java, "subtrack.db").build().also { INSTANCE = it }
        }
    }
}
