using System.Text.RegularExpressions;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Storage;
using Npgsql;

namespace RegistrationService.Data;

/// Tablonun duracagi PostgreSQL schema'si. SQLite'ta null.
public record DatabaseSettings(string? Schema);

/// Veritabani secimi ve tablo olusturma:
/// - DATABASE_URL yoksa: lokal SQLite dosyasi (DB_PATH)
/// - DATABASE_URL varsa: ortak PostgreSQL sunucusu, tablo kendi schema'sinda (DB_SCHEMA)
public static partial class DatabaseSetup
{
    public const string DefaultSchema = "registration";

    [GeneratedRegex("^[a-z_][a-z0-9_]{0,62}$")]
    private static partial Regex SchemaNamePattern();

    /// Render'in verdigi "postgres://user:pass@host:5432/db" adresini
    /// Npgsql'in bekledigi "Host=...;Username=..." bicimine cevirir.
    /// Zaten "Host=..." bicimindeyse oldugu gibi birakir.
    public static string ToNpgsqlConnectionString(string databaseUrl)
    {
        if (!databaseUrl.Contains("://"))
            return databaseUrl;

        var uri = new Uri(databaseUrl);
        var userInfo = uri.UserInfo.Split(':', 2);
        var builder = new NpgsqlConnectionStringBuilder
        {
            Host = uri.Host,
            Port = uri.IsDefaultPort || uri.Port <= 0 ? 5432 : uri.Port,
            Database = Uri.UnescapeDataString(uri.AbsolutePath.TrimStart('/')),
            Username = Uri.UnescapeDataString(userInfo[0]),
            Password = userInfo.Length > 1 ? Uri.UnescapeDataString(userInfo[1]) : null
        };

        foreach (var pair in uri.Query.TrimStart('?').Split('&', StringSplitOptions.RemoveEmptyEntries))
        {
            var parts = pair.Split('=', 2);
            if (parts.Length == 2 && parts[0].Equals("sslmode", StringComparison.OrdinalIgnoreCase) &&
                Enum.TryParse<SslMode>(parts[1], ignoreCase: true, out var sslMode))
                builder.SslMode = sslMode;
        }

        return builder.ConnectionString;
    }

    /// Schema adi SQL'e eklendigi icin sadece guvenli karakterlere izin verilir.
    public static string ValidateSchemaName(string schema) =>
        SchemaNamePattern().IsMatch(schema)
            ? schema
            : throw new ArgumentException($"Invalid DB_SCHEMA '{schema}'. Use lowercase letters, digits and '_'.");

    /// Tabloyu yoksa olusturur. Ortak PostgreSQL'de EnsureCreated kullanilamaz: veritabaninda
    /// baska gruplarin tablolari varsa hicbir sey yapmaz. Bu yuzden schema ve tablo ayrica kontrol edilir.
    public static void Initialize(RegistrationDbContext db)
    {
        if (!db.Database.IsNpgsql())
        {
            db.Database.EnsureCreated();
            return;
        }

        var schema = ValidateSchemaName(db.Schema ?? DefaultSchema);
        db.Database.ExecuteSqlRaw("CREATE SCHEMA IF NOT EXISTS \"" + schema + "\"");

        var tableExists = db.Database.SqlQueryRaw<bool>(
            "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = {0} AND table_name = 'Registrations') AS \"Value\"",
            schema).Single();

        if (!tableExists)
            db.GetService<IRelationalDatabaseCreator>().CreateTables();
    }
}
