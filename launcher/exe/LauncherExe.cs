// ZenClient Launcher.exe: carries "ZenClient Launcher.jar" inside it (as the resource "launcher.jar"), unpacks it to
// %LOCALAPPDATA%\ZenClient Launcher and starts it with a Java 21 or newer found on this computer, telling it that the
// ZenClient builds are in the folder this exe is in. Built by the launcherExe Gradle task with the csc.exe that comes
// with Windows (C# 5, .NET Framework 4). Compiled with /define:QUICK it is "ZenClient Quick Play.exe", which opens the
// compact Quick Play window instead (same jar, --quick).
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Reflection;
using System.Security.Cryptography;
using System.Windows.Forms;

#if QUICK
[assembly: AssemblyTitle("ZenClient Quick Play")]
#else
[assembly: AssemblyTitle("ZenClient Launcher")]
#endif
[assembly: AssemblyProduct("ZenClient")]
[assembly: AssemblyVersion("1.6.0.0")]
[assembly: AssemblyFileVersion("1.6.0.0")]

static class LauncherExe
{
    const string Title = "ZenClient Launcher";

    [STAThread]
    static int Main()
    {
        string here = AppDomain.CurrentDomain.BaseDirectory.TrimEnd('\\');
        string jar;
        try
        {
            jar = Unpack();
        }
        catch (Exception e)
        {
            Fail("Could not unpack the launcher: " + e.Message);
            return 1;
        }
        string java = FindJava();
        if (java == null)
        {
            Fail("No Java 21 or newer was found.\n\nInstall Java 21 (or newer), or start Minecraft once from Dawn, then open ZenClient Launcher again.");
            return 1;
        }
        try
        {
            // ZENCLIENT_LAUNCHER_ARGS adds options for testing (--no-window, --dawn, --home, --port, --token)
            string extra = Environment.GetEnvironmentVariable("ZENCLIENT_LAUNCHER_ARGS");
#if QUICK
            string mode = " --quick";
#else
            string mode = "";
#endif
            ProcessStartInfo start = new ProcessStartInfo(java, "-jar " + Quote(jar) + " --builds " + Quote(here) + mode + (string.IsNullOrEmpty(extra) ? "" : " " + extra));
            start.UseShellExecute = false;
            start.WorkingDirectory = Path.GetDirectoryName(jar);
            Process.Start(start);
        }
        catch (Exception e)
        {
            Fail("Could not start Java (" + java + "): " + e.Message);
            return 1;
        }
        return 0;
    }

    /** Writes the jar once per content (its hash is in the name) and removes older copies that are not in use. */
    static string Unpack()
    {
        byte[] bytes;
        using (Stream s = Assembly.GetExecutingAssembly().GetManifestResourceStream("launcher.jar"))
        using (MemoryStream m = new MemoryStream())
        {
            s.CopyTo(m);
            bytes = m.ToArray();
        }
        string hash;
        using (SHA256 sha = SHA256.Create())
        {
            hash = BitConverter.ToString(sha.ComputeHash(bytes)).Replace("-", "").Substring(0, 12).ToLowerInvariant();
        }
        string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), Title);
        Directory.CreateDirectory(dir);
        string jar = Path.Combine(dir, "launcher-" + hash + ".jar");
        if (!File.Exists(jar) || new FileInfo(jar).Length != bytes.Length)
        {
            string part = jar + ".part";
            File.WriteAllBytes(part, bytes);
            if (File.Exists(jar))
            {
                File.Delete(jar);
            }
            File.Move(part, jar);
        }
        foreach (string old in Directory.GetFiles(dir, "launcher-*.jar"))
        {
            if (!string.Equals(old, jar, StringComparison.OrdinalIgnoreCase))
            {
                try { File.Delete(old); } catch (IOException) { } catch (UnauthorizedAccessException) { }
            }
        }
        return jar;
    }

    /** JAVA_HOME, installed JDKs, then the Java Dawn downloads for the game; the newest that is 21+. PATH last (its version is unknown). */
    static string FindJava()
    {
        List<string> homes = new List<string>();
        string javaHome = Environment.GetEnvironmentVariable("JAVA_HOME");
        if (!string.IsNullOrEmpty(javaHome))
        {
            homes.Add(javaHome);
        }
        foreach (string root in new string[] {
            Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles),
            Environment.GetEnvironmentVariable("ProgramW6432") ?? "" })
        {
            foreach (string vendor in new string[] { "Java", "Eclipse Adoptium", "Zulu", "Microsoft", "Amazon Corretto", "BellSoft" })
            {
                AddChildren(homes, Path.Combine(root, vendor));
            }
        }
        string runtimes = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), @".dawn\cache\minecraft\cache\java-runtimes");
        if (Directory.Exists(runtimes))
        {
            foreach (string runtime in Directory.GetDirectories(runtimes))
            {
                string windows = Path.Combine(runtime, "windows");
                if (Directory.Exists(windows))
                {
                    foreach (string build in Directory.GetDirectories(windows))
                    {
                        homes.Add(Path.Combine(build, "home"));
                    }
                }
            }
        }
        string best = null;
        int bestVersion = 0;
        foreach (string home in homes)
        {
            string javaw = Path.Combine(home, @"bin\javaw.exe");
            int version = JavaVersion(home);
            if (File.Exists(javaw) && version >= 21 && version > bestVersion)
            {
                best = javaw;
                bestVersion = version;
            }
        }
        if (best != null)
        {
            return best;
        }
        foreach (string dir in (Environment.GetEnvironmentVariable("PATH") ?? "").Split(';'))
        {
            try
            {
                string javaw = Path.Combine(dir.Trim().Trim('"'), "javaw.exe");
                if (dir.Trim().Length > 0 && File.Exists(javaw))
                {
                    return javaw;
                }
            }
            catch (ArgumentException) { }
        }
        return null;
    }

    static void AddChildren(List<string> homes, string dir)
    {
        if (Directory.Exists(dir))
        {
            homes.AddRange(Directory.GetDirectories(dir));
        }
    }

    /** The major version from the "release" file of a Java home (JAVA_VERSION="21.0.12"), or 0. */
    static int JavaVersion(string home)
    {
        try
        {
            string release = Path.Combine(home, "release");
            if (!File.Exists(release))
            {
                return 0;
            }
            foreach (string line in File.ReadAllLines(release))
            {
                if (line.StartsWith("JAVA_VERSION="))
                {
                    string v = line.Substring("JAVA_VERSION=".Length).Trim('"');
                    string[] parts = v.Split('.', '_', '-', '+');
                    int major = int.Parse(parts[0]);
                    return major == 1 && parts.Length > 1 ? int.Parse(parts[1]) : major;
                }
            }
        }
        catch (Exception) { }
        return 0;
    }

    static string Quote(string s)
    {
        return "\"" + s.TrimEnd('\\') + "\"";
    }

    static void Fail(string message)
    {
        MessageBox.Show(message, Title, MessageBoxButtons.OK, MessageBoxIcon.Error);
    }
}
