# JForge

JForge is a Java Swing IDE for console programs. You can edit a single Java file or a project, read compiler errors, enter input and run saved test cases.

## Run JForge

Install a full JDK (17 or later). From the JForge folder, build the jar and start it:

```sh
sh build.sh
java -jar JForge.jar
```

On Windows, use the build commands under **Build and test** instead of `build.sh`.

To open the factorial example with its main file selected:

```sh
java -jar JForge.jar examples/NumberLab examples/NumberLab/src/lab/NumberLab.java
```

Click **Run**, type `5` in the **Program input** field and press Enter. NumberLab prints `120`. Under **Test cases**, click **Run Tests** to try 0, 5, 13 and 20.

## Editor and console

| Action | Control |
| --- | --- |
| Open a project | File → Open project. Double-click a Java file in the project tree. |
| Create a file | File → New file. Choose a template and enter a class name. |
| Close a file | Click **×** on its editor tab. For unsaved edits, choose Save, Discard or Cancel. |
| Compile | F9. Double-click a row in Problems to open the reported line. |
| Run | F5. Choose the main class if the project has more than one. |
| Send input | Type a line in the console and press Enter. End input sends EOF. |
| Stop | Shift+F5. During compilation, the stop takes effect when javac returns. |
| Run saved cases | Open **Test cases** and click **Run Tests**, or press F6. The first unsuccessful case opens automatically. Compare expected and actual output side by side. **Run details** shows the input, exit code and any errors. |
| Restore a snapshot | Project → Restore snapshot. Review the restored tabs and save the files you want to keep. |

On keyboards with media keys, hold Fn to use the function shortcuts. Each project build compiles its Java sources together. Open exercises that reuse the same class names as separate projects.

## Examples

In **NumberLab**, change the type of `product` in `Factorial.java` from `long` to `int` and run the cases again. Input 5 still passes. Select **Beyond int range** to see `Token 2: expected "6227020800", got "1932053504"` under **Ignore whitespace**. The prompt is token 1 and the factorial is token 2. Under **Exact text**, the result gives the line and column of the first difference, including spaces and line endings. Restore `long` to pass all four cases.

In **StopLab**, run `Counter.java`. It keeps counting until you click **Stop**.

## Build and test

On macOS or Linux:

```sh
sh build.sh
sh check.sh
```

On Windows, from the JForge folder:

```text
javac --release 17 -encoding UTF-8 -d build/classes -sourcepath src src/jforge/Main.java
jar --create --file JForge.jar --main-class jforge.Main -C build/classes .
javac --release 17 -encoding UTF-8 -d build/check -sourcepath "src;tests" tests/jforge/ui/ProjectChecks.java
java -Djava.awt.headless=true -cp build/check jforge.ui.ProjectChecks
```

## Project files

- `src/jforge/editor` contains the editor, syntax highlighting and source templates.
- `src/jforge/core` contains the compiler, program runner, test comparisons and file storage.
- `src/jforge/ui` contains the Swing window, menus, console and results panels.
- `tests/jforge/ui/ProjectChecks.java` runs the project checks on temporary files.
- `report` contains the project report as a PDF.

JForge stores settings, recent files, the last 200 history entries, test cases and snapshots in `~/.jforge`. Set `-Djforge.home=path` before `-jar` to use another directory. Student programs run under your own account in a separate JVM.

Test cases compare standard output and show standard error separately. **Exact text** preserves whitespace after normalising line endings. **Ignore whitespace** compares tokens in order. Each case has a time limit of 1–60 seconds. Each output stream can hold 65,536 UTF-16 code units before the runner reports an output limit.
